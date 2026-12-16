package org.etd.compliance.engine.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.etd.compliance.engine.config.ComplianceProbeProperties;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.controller.vo.TrademarkSyncResultVO;
import org.etd.compliance.engine.core.RuleEngineSnapshotManager;
import org.etd.compliance.engine.entity.CompliancePolicySourceEntity;
import org.etd.compliance.engine.entity.ComplianceTrademarkCatalogEntity;
import org.etd.compliance.engine.mapper.CompliancePolicySourceMapper;
import org.etd.compliance.engine.mapper.ComplianceTrademarkCatalogMapper;
import org.springframework.stereotype.Service;

/** 开源商标与品牌目录同步服务（当前支持从 Simple Icons 官方 JSON 增量同步至数据库并热刷新快照）。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TrademarkCatalogSyncService {

    private static final int MAX_REDIRECT_HOPS = 6;
    private static final int BUFFER_SIZE = 8192;
    private static final int MAX_SIMPLE_ICONS_BYTES = 16 * 1024 * 1024;
    private static final int MIN_BRAND_NAME_LENGTH = 3;
    private static final int DEFAULT_SYNC_SORT = 500;
    private static final String USER_AGENT = "ETD-Compliance-TrademarkSync/1.0";
    private static final String CATEGORY_SYNCED_BRAND = "CLOUD_DEV";
    private static final String RISK_MEDIUM = "MEDIUM";
    private static final String DEFAULT_SOURCE_URL = "https://github.com/simple-icons/simple-icons";

    private static final Set<String> GENERIC_SINGLE_WORD_STOPWORDS = Set.of(
            "one", "box", "arc", "air", "pro", "plus", "max", "mini", "lite", "go", "now", "new",
            "app", "web", "net", "hub", "lab", "labs", "dev", "code", "data", "cloud", "link",
            "note", "notes", "mail", "chat", "talk", "call", "meet", "live", "play", "game",
            "music", "video", "photo", "camera", "clock", "timer", "scan", "sync", "cast",
            "flow", "spark", "pulse", "wave", "line", "grid", "core", "base", "edge", "open",
            "free", "fast", "safe", "smart", "clean", "clear", "simple", "easy", "quick",
            "target", "orbit", "atlas", "nova", "echo", "aura", "zen", "mint", "leaf", "rose",
            "star", "moon", "sun", "sky", "blue", "red", "green", "black", "white", "gold");

    private final CompliancePolicySourceMapper policySourceMapper;
    private final ComplianceTrademarkCatalogMapper trademarkMapper;
    private final RuleEngineSnapshotManager snapshotManager;
    private final ComplianceProbeProperties probeProperties;
    private final ObjectMapper objectMapper;

    /** 查询数据库中全部已入库的品牌与商标风控目录（可按分类或数据源筛选）。 */
    public List<ComplianceTrademarkCatalogEntity> listTrademarks(String category, String sourceCode) {
        LambdaQueryWrapper<ComplianceTrademarkCatalogEntity> query =
                new LambdaQueryWrapper<ComplianceTrademarkCatalogEntity>();
        if (category != null && !category.isBlank()) {
            query.eq(ComplianceTrademarkCatalogEntity::getBrandCategory, category.trim().toUpperCase(Locale.ROOT));
        }
        if (sourceCode != null && !sourceCode.isBlank()) {
            query.eq(ComplianceTrademarkCatalogEntity::getSourceCode, sourceCode.trim());
        }
        query.orderByAsc(ComplianceTrademarkCatalogEntity::getSort);
        query.orderByAsc(ComplianceTrademarkCatalogEntity::getId);
        return trademarkMapper.selectList(query);
    }

    /** 根据 compliance_policy_source 中的 simple_icons_catalog 地址同步海外品牌词库并刷新引擎快照。 */
    public TrademarkSyncResultVO syncFromSimpleIcons() {
        Instant now = Instant.now();
        TrademarkSyncResultVO result = initResult(ComplianceEngineConstant.SOURCE_CODE_SIMPLE_ICONS, now);
        CompliancePolicySourceEntity source = findPolicySource(ComplianceEngineConstant.SOURCE_CODE_SIMPLE_ICONS);
        if (source == null || source.getSourceUrl() == null || source.getSourceUrl().isBlank()) {
            result.setErrorMessage("Policy source simple_icons_catalog is not configured");
            return result;
        }
        result.setSourceUrl(source.getSourceUrl());
        String rawJson = fetchPublicJson(source.getSourceUrl(), result);
        if (rawJson == null) {
            updatePolicySourceCheckTime(source, null, now);
            return result;
        }
        applySimpleIconsJson(rawJson, source, result, now);
        snapshotManager.reload();
        return result;
    }

    /** 解析 Simple Icons JSON 文本并过滤生成标准待入库记录（便于离线单测与批量同步共用）。 */
    public List<ComplianceTrademarkCatalogEntity> parseSimpleIconsJson(String rawJson, Instant syncedAt) {
        List<ComplianceTrademarkCatalogEntity> parsed = new ArrayList<ComplianceTrademarkCatalogEntity>();
        if (rawJson == null || rawJson.isBlank()) {
            return parsed;
        }
        JsonNode items = extractSimpleIconsArray(rawJson);
        if (items == null || !items.isArray()) {
            return parsed;
        }
        Set<String> seenCodes = new LinkedHashSet<String>();
        for (JsonNode item : items) {
            ComplianceTrademarkCatalogEntity entity = buildEntityFromSimpleIcon(item, syncedAt, seenCodes);
            if (entity != null) {
                parsed.add(entity);
            }
        }
        return parsed;
    }

    private void applySimpleIconsJson(
            String rawJson,
            CompliancePolicySourceEntity source,
            TrademarkSyncResultVO result,
            Instant now) {
        List<ComplianceTrademarkCatalogEntity> candidates = parseSimpleIconsJson(rawJson, now);
        result.setFetchedCount(candidates.size());
        Map<String, ComplianceTrademarkCatalogEntity> existingByCode = loadExistingByBrandCode();
        int inserted = 0;
        int updated = 0;
        int skipped = 0;
        for (ComplianceTrademarkCatalogEntity candidate : candidates) {
            ComplianceTrademarkCatalogEntity existing = existingByCode.get(candidate.getBrandCode());
            if (existing == null) {
                candidate.setId(IdWorker.getId());
                trademarkMapper.insert(candidate);
                existingByCode.put(candidate.getBrandCode(), candidate);
                inserted++;
            } else if (ComplianceEngineConstant.SOURCE_CODE_SIMPLE_ICONS.equals(existing.getSourceCode())) {
                mergeSyncedFields(existing, candidate, now);
                trademarkMapper.updateById(existing);
                updated++;
            } else {
                skipped++;
            }
        }
        result.setInsertedCount(inserted);
        result.setUpdatedCount(updated);
        result.setSkippedCount(skipped);
        updatePolicySourceCheckTime(source, sha256Hex(rawJson), now);
    }

    private void mergeSyncedFields(
            ComplianceTrademarkCatalogEntity existing,
            ComplianceTrademarkCatalogEntity candidate,
            Instant now) {
        existing.setBrandName(candidate.getBrandName());
        existing.setAliasesJson(candidate.getAliasesJson());
        if (candidate.getSourceUrl() != null && !candidate.getSourceUrl().isBlank()) {
            existing.setSourceUrl(candidate.getSourceUrl());
        }
        existing.setVerifiedAt(now);
    }

    private Map<String, ComplianceTrademarkCatalogEntity> loadExistingByBrandCode() {
        List<ComplianceTrademarkCatalogEntity> all = trademarkMapper.selectList(null);
        Map<String, ComplianceTrademarkCatalogEntity> map =
                new HashMap<String, ComplianceTrademarkCatalogEntity>(all.size());
        for (ComplianceTrademarkCatalogEntity item : all) {
            if (item.getBrandCode() != null) {
                map.put(item.getBrandCode(), item);
            }
        }
        return map;
    }

    private JsonNode extractSimpleIconsArray(String rawJson) {
        try {
            JsonNode root = objectMapper.readTree(rawJson);
            if (root.isArray()) {
                return root;
            }
            if (root.has("icons") && root.get("icons").isArray()) {
                return root.get("icons");
            }
            return null;
        } catch (Exception ex) {
            log.warn("Failed to parse Simple Icons JSON: {}", ex.getMessage());
            return null;
        }
    }

    private ComplianceTrademarkCatalogEntity buildEntityFromSimpleIcon(
            JsonNode item, Instant syncedAt, Set<String> seenCodes) {
        String title = item.path("title").asText("").trim();
        if (!isValidBrandTitle(title)) {
            return null;
        }
        String brandCode = normalizeBrandCode(item.path("slug").asText(""), title);
        if (brandCode.isEmpty() || !seenCodes.add(brandCode)) {
            return null;
        }
        String aliasesJson = extractAliasesJson(item.path("aliases"));
        String guidelinesUrl = item.path("guidelines").asText("").trim();
        String sourceUrl = !guidelinesUrl.isEmpty()
                ? guidelinesUrl
                : item.path("source").asText(DEFAULT_SOURCE_URL).trim();

        ComplianceTrademarkCatalogEntity entity = new ComplianceTrademarkCatalogEntity();
        entity.setBrandCode(brandCode);
        entity.setBrandName(title);
        entity.setBrandCategory(CATEGORY_SYNCED_BRAND);
        entity.setAliasesJson(aliasesJson);
        entity.setRiskLevel(RISK_MEDIUM);
        entity.setMatchScope(ComplianceEngineConstant.TRADEMARK_SCOPE_TITLE_ONLY);
        entity.setSourceCode(ComplianceEngineConstant.SOURCE_CODE_SIMPLE_ICONS);
        entity.setSourceUrl(sourceUrl.length() > 512 ? sourceUrl.substring(0, 512) : sourceUrl);
        entity.setVerifiedAt(syncedAt);
        entity.setSort(DEFAULT_SYNC_SORT);
        return entity;
    }

    private boolean isValidBrandTitle(String title) {
        if (title.length() < MIN_BRAND_NAME_LENGTH || title.length() > 120) {
            return false;
        }
        String lower = title.toLowerCase(Locale.ROOT);
        return !GENERIC_SINGLE_WORD_STOPWORDS.contains(lower);
    }

    private String normalizeBrandCode(String slug, String title) {
        String raw = (slug != null && !slug.isBlank()) ? slug.trim() : title;
        String normalized = raw.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
        if (normalized.length() > 64) {
            return normalized.substring(0, 64);
        }
        return normalized;
    }

    private String extractAliasesJson(JsonNode aliasesNode) {
        Set<String> aliases = new LinkedHashSet<String>();
        collectAliasValues(aliasesNode.path("aka"), aliases);
        collectAliasValues(aliasesNode.path("old"), aliases);
        try {
            return objectMapper.writeValueAsString(new ArrayList<String>(aliases));
        } catch (Exception ex) {
            return "[]";
        }
    }

    private void collectAliasValues(JsonNode node, Set<String> target) {
        if (node == null || !node.isArray()) {
            return;
        }
        for (JsonNode elem : node) {
            String val = elem.asText("").trim();
            if (isValidBrandTitle(val)) {
                target.add(val);
            }
        }
    }

    private CompliancePolicySourceEntity findPolicySource(String sourceCode) {
        LambdaQueryWrapper<CompliancePolicySourceEntity> query =
                new LambdaQueryWrapper<CompliancePolicySourceEntity>();
        query.eq(CompliancePolicySourceEntity::getSourceCode, sourceCode);
        query.last("limit 1");
        return policySourceMapper.selectOne(query);
    }

    private void updatePolicySourceCheckTime(
            CompliancePolicySourceEntity source, String newHash, Instant checkedAt) {
        source.setLastCheckedAt(checkedAt);
        if (newHash != null && !newHash.equals(source.getLastContentHash())) {
            source.setLastContentHash(newHash);
            source.setLastChangedAt(checkedAt);
        }
        policySourceMapper.updateById(source);
    }

    private TrademarkSyncResultVO initResult(String sourceCode, Instant syncedAt) {
        TrademarkSyncResultVO result = new TrademarkSyncResultVO();
        result.setSourceCode(sourceCode);
        result.setSyncedAt(syncedAt);
        return result;
    }

    private String fetchPublicJson(String rawUrl, TrademarkSyncResultVO result) {
        String currentUrl = rawUrl;
        for (int hops = 0; hops <= MAX_REDIRECT_HOPS; hops++) {
            HttpURLConnection conn = null;
            try {
                URI uri = URI.create(currentUrl);
                if (!isHttpPublicUri(uri)) {
                    result.setErrorMessage("Blocked non-public or invalid source host");
                    return null;
                }
                conn = openConnection(uri);
                int status = conn.getResponseCode();
                if (isRedirectStatus(status)) {
                    String location = conn.getHeaderField("Location");
                    if (location == null || location.isBlank()) {
                        result.setErrorMessage("Redirect without Location header");
                        return null;
                    }
                    currentUrl = uri.resolve(location.trim()).toString();
                    continue;
                }
                if (status < 200 || status >= 300) {
                    result.setErrorMessage("HTTP " + status);
                    return null;
                }
                return readBoundedBody(conn.getInputStream());
            } catch (Exception ex) {
                result.setErrorMessage(ex.getMessage());
                return null;
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        }
        result.setErrorMessage("Too many redirects");
        return null;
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

    private boolean isHttpPublicUri(URI uri) {
        String scheme = uri.getScheme();
        String host = uri.getHost();
        boolean validScheme = "https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme);
        return validScheme && host != null && isPublicHostSafe(host);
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
        int read;
        while ((read = inputStream.read(buffer)) != -1) {
            int remaining = MAX_SIMPLE_ICONS_BYTES - total;
            if (remaining <= 0) {
                break;
            }
            int toWrite = Math.min(read, remaining);
            output.write(buffer, 0, toWrite);
            total += toWrite;
        }
        return output.toString(StandardCharsets.UTF_8);
    }

    private String sha256Hex(String content) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(content.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception ex) {
            return "";
        }
    }
}
