package org.etd.compliance.engine.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import lombok.RequiredArgsConstructor;
import org.etd.compliance.engine.config.ComplianceProbeProperties;
import org.etd.compliance.engine.core.PolicyDocument;
import org.etd.compliance.engine.entity.CompliancePolicySourceEntity;
import org.etd.compliance.engine.mapper.CompliancePolicySourceMapper;
import org.etd.compliance.engine.model.PolicyCheck;
import org.etd.compliance.engine.model.PolicyFetch;
import org.etd.framework.common.core.constants.BasicConstant;
import org.springframework.stereotype.Service;

/** 只访问管理员已授权的 HTTPS 文档。抓取在事务之外完成，禁止自动跳到其他文档。 */
@Service
@RequiredArgsConstructor
public class PolicySourceMonitorService {
    private static final int MAX_REDIRECT_HOPS = 4;
    private static final String USER_AGENT = "ETD-Compliance-PolicyMonitor/1.0";
    private final ComplianceProbeProperties probeProperties;

    private final CompliancePolicySourceMapper sources;

    /** 仅返回启用且有明确巡检授权的地址。 */
    public List<CompliancePolicySourceEntity> listPolicySources() {
        LambdaQueryWrapper<CompliancePolicySourceEntity> query = new LambdaQueryWrapper<>();
        query.eq(CompliancePolicySourceEntity::getDataStatus, BasicConstant.DataStatus.ENABLED_CODE);
        query.eq(CompliancePolicySourceEntity::getMonitorEnabled, true);
        query.orderByAsc(CompliancePolicySourceEntity::getId);
        return sources.selectList(query);
    }

    /** 以抓取前的修订和授权条件作并发校验，失败时保留上一次成功摘要。 */
    public boolean updateResult(CompliancePolicySourceEntity source, PolicyFetch fetch, PolicyCheck result) {
        LambdaUpdateWrapper<CompliancePolicySourceEntity> update = new LambdaUpdateWrapper<>();
        update.eq(CompliancePolicySourceEntity::getId, source.getId())
                .eq(CompliancePolicySourceEntity::getDataStatus, BasicConstant.DataStatus.ENABLED_CODE)
                .eq(CompliancePolicySourceEntity::getMonitorEnabled, true)
                .eq(CompliancePolicySourceEntity::getSourceCode, source.getSourceCode())
                .eq(CompliancePolicySourceEntity::getSourceUrl, source.getSourceUrl())
                .eq(CompliancePolicySourceEntity::getSourceType, source.getSourceType())
                .eq(CompliancePolicySourceEntity::getOfficial, source.getOfficial())
                .eq(CompliancePolicySourceEntity::getVersion, source.getVersion())
                .set(CompliancePolicySourceEntity::getVersion, source.getVersion() + 1)
                .set(CompliancePolicySourceEntity::getLastCheckedAt, result.checkedAt())
                .set(CompliancePolicySourceEntity::getLastHttpStatus, fetch.status())
                .set(CompliancePolicySourceEntity::getLastError, fetch.error())
                .set(CompliancePolicySourceEntity::getLastResolvedUrl, fetch.url());
        if (source.getOfficial()) {
            update.eq(CompliancePolicySourceEntity::getMonitorTitle, source.getMonitorTitle());
        }
        if (fetch.error() == null) {
            update.set(CompliancePolicySourceEntity::getLastContentHash, result.currentHash());
            if (result.changed() || result.baselineInitialized()) {
                update.set(CompliancePolicySourceEntity::getLastChangedAt, result.changed() ? result.checkedAt() : null);
            }
        }
        return sources.update(null, update) == 1;
    }

    /** 并发巡检，按传入的授权来源顺序返回，单个网络错误不影响其他来源。 */
    public List<PolicyFetch> fetchSourceList(List<CompliancePolicySourceEntity> sources) {
        List<Future<PolicyFetch>> futures = new ArrayList<Future<PolicyFetch>>(sources.size());
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (CompliancePolicySourceEntity source : sources) {
                Future<PolicyFetch> future = executor.submit(() -> fetchPublicUrl(source));
                futures.add(future);
            }
            return collectResults(futures);
        }
    }

    private List<PolicyFetch> collectResults(List<Future<PolicyFetch>> futures) {
        List<PolicyFetch> outcomes = new ArrayList<PolicyFetch>(futures.size());
        for (Future<PolicyFetch> future : futures) {
            try {
                PolicyFetch outcome = future.get();
                outcomes.add(outcome);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                PolicyFetch interruptedOutcome = new PolicyFetch(0, null, null, "巡检中断");
                outcomes.add(interruptedOutcome);
            } catch (Exception ex) {
                PolicyFetch errorOutcome = new PolicyFetch(0, null, null, "巡检执行异常");
                outcomes.add(errorOutcome);
            }
        }
        return outcomes;
    }

    private PolicyFetch fetchPublicUrl(CompliancePolicySourceEntity source) {
        String current = source.getSourceUrl();
        for (int hop = 0; hop <= MAX_REDIRECT_HOPS; hop++) {
            HttpURLConnection conn = null;
            int status = 0;
            try {
                URI uri = URI.create(current);
                if (!isHttpPublicUri(uri) || !PolicyDocument.sameDocument(source.getSourceUrl(), current)) {
                    return new PolicyFetch(status, current, null, "非授权公开地址");
                }
                conn = openConnection(uri);
                status = conn.getResponseCode();
                if (!isRedirectStatus(status)) {
                    return readDocument(conn, status, current, source);
                }
                String next = resolveRedirectUrl(uri, conn.getHeaderField("Location"));
                if (next == null || !PolicyDocument.sameDocument(current, next)) {
                    return new PolicyFetch(status, current, null, "重定向到其他文档，请核对并更新授权地址");
                }
                current = next;
            } catch (Exception ex) {
                return new PolicyFetch(status, current, null, "连接或读取失败，请核对网络及地址");
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        }
        return new PolicyFetch(0, current, null, "重定向次数超限");
    }

    private PolicyFetch readDocument(HttpURLConnection conn, int status, String url,
            CompliancePolicySourceEntity source) throws Exception {
        if (status != HttpURLConnection.HTTP_OK) {
            return new PolicyFetch(status, url, null, "HTTP " + status);
        }
        int limit = probeProperties.getPolicyMaxBodyBytes();
        try (InputStream stream = conn.getInputStream()) {
            byte[] bytes = stream.readNBytes(limit + 1);
            long length = conn.getContentLengthLong();
            if (bytes.length > limit || (length >= 0 && length != bytes.length)) {
                return new PolicyFetch(status, url, null, "正文超限或传输不完整");
            }
            String raw = new String(bytes, StandardCharsets.UTF_8);
            String text = PolicyDocument.extract(source.getSourceType(), raw, source.getMonitorTitle());
            return new PolicyFetch(status, url, text, null);
        } catch (IllegalArgumentException ex) {
            return new PolicyFetch(status, url, null, ex.getMessage());
        }
    }

    private boolean isHttpPublicUri(URI uri) {
        return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && uri.getUserInfo() == null
                && (uri.getPort() == -1 || uri.getPort() == 443) && isPublicHostSafe(uri.getHost());
    }

    private HttpURLConnection openConnection(URI uri) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) uri.toURL().openConnection();
        conn.setRequestMethod("GET");
        conn.setInstanceFollowRedirects(false);
        conn.setConnectTimeout(probeProperties.getConnectTimeoutMs());
        conn.setReadTimeout(probeProperties.getReadTimeoutMs());
        conn.setRequestProperty("User-Agent", USER_AGENT);
        conn.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
        return conn;
    }

    private boolean isRedirectStatus(int status) {
        return status == 301 || status == 302 || status == 303 || status == 307 || status == 308;
    }

    private String resolveRedirectUrl(URI currentUri, String location) {
        if (location == null || location.isBlank()) {
            return null;
        }
        return currentUri.resolve(location.trim()).toString();
    }

    private boolean isPublicHostSafe(String host) {
        try {
            InetAddress[] addresses = InetAddress.getAllByName(host);
            if (addresses.length == 0) {
                return false;
            }
            for (InetAddress address : addresses) {
                if (address.isAnyLocalAddress()
                        || address.isLoopbackAddress()
                        || address.isLinkLocalAddress()
                        || address.isSiteLocalAddress()
                        || address.isMulticastAddress()) {
                    return false;
                }
            }
            return true;
        } catch (Exception ex) {
            return false;
        }
    }
}
