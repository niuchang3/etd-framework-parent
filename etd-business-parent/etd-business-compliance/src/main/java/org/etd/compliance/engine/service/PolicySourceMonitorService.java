package org.etd.compliance.engine.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.etd.compliance.engine.config.ComplianceProbeProperties;
import org.etd.compliance.engine.controller.vo.PolicySourceCheckResultVO;
import org.etd.compliance.engine.entity.CompliancePolicySourceEntity;
import org.etd.compliance.engine.mapper.CompliancePolicySourceMapper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/** 官方政策与 SDK 文档变更自动巡检服务：定时抓取、SHA-256 Hash 比对与变更告警。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PolicySourceMonitorService {

    private static final int MAX_REDIRECT_HOPS = 8;
    private static final int BUFFER_SIZE = 4096;
    private static final int MIN_BODY_BYTES = 262144;
    private static final String USER_AGENT = "ETD-Compliance-PolicyMonitor/1.0";

    private final CompliancePolicySourceMapper policySourceMapper;
    private final ComplianceProbeProperties probeProperties;

    /** 每日凌晨 04:00 自动巡检全部启用中的官方政策源。 */
    @Scheduled(cron = "0 0 4 * * ?")
    public void scheduledCheckAllSources() {
        List<PolicySourceCheckResultVO> results = checkAllSources();
        int changedCount = 0;
        for (PolicySourceCheckResultVO item : results) {
            if (item.isChanged()) {
                changedCount++;
            }
        }
        log.info("Scheduled policy source monitor completed: checked={}, changed={}",
                results.size(), changedCount);
    }

    /** 查询全部官方政策监控源。 */
    public List<CompliancePolicySourceEntity> listPolicySources() {
        LambdaQueryWrapper<CompliancePolicySourceEntity> query =
                new LambdaQueryWrapper<CompliancePolicySourceEntity>();
        query.orderByAsc(CompliancePolicySourceEntity::getId);
        return policySourceMapper.selectList(query);
    }

    /** 立即巡检全部官方政策源，并发抓取后按顺序更新 last_checked_at / last_content_hash / last_changed_at。 */
    public List<PolicySourceCheckResultVO> checkAllSources() {
        List<CompliancePolicySourceEntity> sources = listPolicySources();
        List<FetchOutcome> outcomes = fetchAllConcurrently(sources);
        List<PolicySourceCheckResultVO> results = new ArrayList<PolicySourceCheckResultVO>(sources.size());
        for (int index = 0; index < sources.size(); index++) {
            CompliancePolicySourceEntity source = sources.get(index);
            FetchOutcome fetched = outcomes.get(index);
            PolicySourceCheckResultVO result = applyCheckOutcome(source, fetched);
            results.add(result);
        }
        return results;
    }

    private List<FetchOutcome> fetchAllConcurrently(List<CompliancePolicySourceEntity> sources) {
        List<Future<FetchOutcome>> futures = new ArrayList<Future<FetchOutcome>>(sources.size());
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (CompliancePolicySourceEntity source : sources) {
                String targetUrl = source.getSourceUrl();
                Callable<FetchOutcome> fetchTask = () -> fetchPublicUrl(targetUrl);
                Future<FetchOutcome> future = executor.submit(fetchTask);
                futures.add(future);
            }
            return collectFetchOutcomes(futures);
        }
    }

    private List<FetchOutcome> collectFetchOutcomes(List<Future<FetchOutcome>> futures) {
        List<FetchOutcome> outcomes = new ArrayList<FetchOutcome>(futures.size());
        for (Future<FetchOutcome> future : futures) {
            try {
                FetchOutcome outcome = future.get();
                outcomes.add(outcome);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                FetchOutcome interruptedOutcome = new FetchOutcome(0, null, "Policy source fetch interrupted");
                outcomes.add(interruptedOutcome);
            } catch (Exception ex) {
                FetchOutcome errorOutcome = new FetchOutcome(0, null, ex.getMessage());
                outcomes.add(errorOutcome);
            }
        }
        return outcomes;
    }

    private PolicySourceCheckResultVO applyCheckOutcome(
            CompliancePolicySourceEntity source, FetchOutcome fetched) {
        Instant now = Instant.now();
        PolicySourceCheckResultVO vo = new PolicySourceCheckResultVO();
        vo.setSourceCode(source.getSourceCode());
        vo.setPlatform(source.getPlatform());
        vo.setSourceUrl(source.getSourceUrl());
        vo.setPreviousHash(source.getLastContentHash());
        vo.setCheckedAt(now);
        vo.setHttpStatus(fetched.statusCode);
        if (fetched.error != null || fetched.body == null) {
            vo.setErrorMessage(fetched.error != null ? fetched.error : "HTTP " + fetched.statusCode);
            source.setLastCheckedAt(now);
            policySourceMapper.updateById(source);
            return vo;
        }
        updateSourceHash(source, vo, fetched.body, now);
        source.setLastCheckedAt(now);
        policySourceMapper.updateById(source);
        return vo;
    }

    private void updateSourceHash(
            CompliancePolicySourceEntity source,
            PolicySourceCheckResultVO vo,
            String responseBody,
            Instant checkedAt) {
        String normalized = normalizeHtmlForHash(responseBody);
        String currentHash = sha256Hex(normalized);
        vo.setCurrentHash(currentHash);
        String previousHash = source.getLastContentHash();
        if (previousHash == null || previousHash.isBlank()) {
            vo.setBaselineInitialized(true);
            source.setLastContentHash(currentHash);
            return;
        }
        if (!previousHash.equals(currentHash)) {
            vo.setChanged(true);
            source.setLastContentHash(currentHash);
            source.setLastChangedAt(checkedAt);
            log.warn("POLICY SOURCE CHANGED [{} | {}]: {} (oldHash={}, newHash={})",
                    source.getPlatform(), source.getSourceCode(), source.getSourceUrl(),
                    previousHash, currentHash);
        }
    }

    private FetchOutcome fetchPublicUrl(String rawUrl) {
        String currentUrl = rawUrl;
        for (int redirectCount = 0; redirectCount <= MAX_REDIRECT_HOPS; redirectCount++) {
            HttpURLConnection conn = null;
            try {
                URI uri = URI.create(currentUrl);
                if (!isHttpPublicUri(uri)) {
                    return new FetchOutcome(0, null, "Blocked non-public or invalid redirect host");
                }
                conn = openConnection(uri);
                int status = conn.getResponseCode();
                if (isRedirectStatus(status)) {
                    String nextUrl = resolveRedirectUrl(uri, conn.getHeaderField("Location"));
                    if (nextUrl == null) {
                        return new FetchOutcome(status, null, "Redirect without Location");
                    }
                    currentUrl = nextUrl;
                    continue;
                }
                if (status < 200 || status >= 300) {
                    return new FetchOutcome(status, null, "HTTP " + status);
                }
                String body = readBoundedBody(conn.getInputStream());
                return new FetchOutcome(status, body, null);
            } catch (Exception ex) {
                return new FetchOutcome(0, null, ex.getMessage());
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        }
        return new FetchOutcome(0, null, "Too many redirects");
    }

    private boolean isHttpPublicUri(URI uri) {
        String scheme = uri.getScheme();
        String host = uri.getHost();
        boolean validScheme = "https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme);
        return validScheme && host != null && isPublicHostSafe(host);
    }

    private HttpURLConnection openConnection(URI uri) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) uri.toURL().openConnection();
        conn.setRequestMethod("GET");
        conn.setInstanceFollowRedirects(false);
        conn.setConnectTimeout(probeProperties.getConnectTimeoutMs());
        conn.setReadTimeout(probeProperties.getReadTimeoutMs());
        conn.setRequestProperty("User-Agent", USER_AGENT);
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

    private String readBoundedBody(InputStream inputStream) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[BUFFER_SIZE];
        int total = 0;
        int limit = Math.max(probeProperties.getMaxBodyBytes(), MIN_BODY_BYTES);
        int read;
        while ((read = inputStream.read(buffer)) != -1) {
            int remaining = limit - total;
            if (remaining <= 0) {
                break;
            }
            int toWrite = Math.min(read, remaining);
            output.write(buffer, 0, toWrite);
            total += toWrite;
        }
        return output.toString(StandardCharsets.UTF_8);
    }

    /** 去除动态 nonce/空白波动，仅对稳定正文计算 SHA-256。 */
    private String normalizeHtmlForHash(String raw) {
        String withoutScripts = raw.replaceAll("(?is)<script[^>]*>.*?</script>", " ");
        String withoutTags = withoutScripts.replaceAll("(?is)<[^>]+>", " ");
        return withoutTags.replaceAll("\\s+", " ").trim();
    }

    private String sha256Hex(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception ex) {
            return String.valueOf(text.hashCode());
        }
    }

    private static final class FetchOutcome {
        private final int statusCode;
        private final String body;
        private final String error;

        private FetchOutcome(int statusCode, String body, String error) {
            this.statusCode = statusCode;
            this.body = body;
            this.error = error;
        }
    }
}
