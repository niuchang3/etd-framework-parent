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

    /** 立即巡检全部官方政策源，更新 last_checked_at / last_content_hash / last_changed_at。 */
    public List<PolicySourceCheckResultVO> checkAllSources() {
        List<CompliancePolicySourceEntity> sources = listPolicySources();
        List<PolicySourceCheckResultVO> results = new ArrayList<PolicySourceCheckResultVO>(sources.size());
        for (CompliancePolicySourceEntity source : sources) {
            results.add(checkSingleSource(source));
        }
        return results;
    }

    private PolicySourceCheckResultVO checkSingleSource(CompliancePolicySourceEntity source) {
        Instant now = Instant.now();
        PolicySourceCheckResultVO vo = new PolicySourceCheckResultVO();
        vo.setSourceCode(source.getSourceCode());
        vo.setPlatform(source.getPlatform());
        vo.setSourceUrl(source.getSourceUrl());
        vo.setPreviousHash(source.getLastContentHash());
        vo.setCheckedAt(now);

        FetchOutcome fetched = fetchPublicUrl(source.getSourceUrl());
        vo.setHttpStatus(fetched.statusCode);
        if (fetched.error != null || fetched.body == null) {
            vo.setErrorMessage(fetched.error != null ? fetched.error : "HTTP " + fetched.statusCode);
            source.setLastCheckedAt(now);
            policySourceMapper.updateById(source);
            return vo;
        }

        String currentHash = sha256Hex(normalizeHtmlForHash(fetched.body));
        vo.setCurrentHash(currentHash);
        String previousHash = source.getLastContentHash();
        if (previousHash == null || previousHash.isBlank()) {
            vo.setBaselineInitialized(true);
            source.setLastContentHash(currentHash);
        } else if (!previousHash.equals(currentHash)) {
            vo.setChanged(true);
            source.setLastContentHash(currentHash);
            source.setLastChangedAt(now);
            log.warn("POLICY SOURCE CHANGED [{} | {}]: {} (oldHash={}, newHash={})",
                    source.getPlatform(), source.getSourceCode(), source.getSourceUrl(),
                    previousHash, currentHash);
        }
        source.setLastCheckedAt(now);
        policySourceMapper.updateById(source);
        return vo;
    }

    private FetchOutcome fetchPublicUrl(String rawUrl) {
        String currentUrl = rawUrl;
        for (int redirectCount = 0; redirectCount < 4; redirectCount++) {
            HttpURLConnection conn = null;
            try {
                URI uri = URI.create(currentUrl);
                String scheme = uri.getScheme();
                String host = uri.getHost();
                if ((!"https".equalsIgnoreCase(scheme) && !"http".equalsIgnoreCase(scheme))
                        || host == null || !isPublicHostSafe(host)) {
                    return new FetchOutcome(0, null, "Blocked non-public or invalid redirect host");
                }
                conn = (HttpURLConnection) uri.toURL().openConnection();
                conn.setRequestMethod("GET");
                conn.setInstanceFollowRedirects(false);
                conn.setConnectTimeout(probeProperties.getConnectTimeoutMs());
                conn.setReadTimeout(probeProperties.getReadTimeoutMs());
                conn.setRequestProperty("User-Agent", "ETD-Compliance-PolicyMonitor/1.0");
                int status = conn.getResponseCode();
                if (status == 301 || status == 302 || status == 303 || status == 307 || status == 308) {
                    String location = conn.getHeaderField("Location");
                    if (location == null || location.isBlank()) {
                        return new FetchOutcome(status, null, "Redirect without Location");
                    }
                    currentUrl = uri.resolve(location.trim()).toString();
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
        byte[] buffer = new byte[4096];
        int total = 0;
        int limit = Math.max(probeProperties.getMaxBodyBytes(), 262144);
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
