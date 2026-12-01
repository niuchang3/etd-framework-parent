package org.etd.compliance.engine.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.Getter;
import org.etd.compliance.engine.controller.vo.DetectedSdkVO;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.model.SdkCatalogModel;
import org.springframework.stereotype.Component;

/** 第三方 SDK 六端指纹识别与 SemVer 最低合规版本比对器。 */
@Component
public class SdkFingerprintMatcher {

    /** 纯平台基础库与编译/网络工具前缀，不涉及隐私、广告或支付合规，不计入未知 SDK 统计。 */
    private static final List<String> IGNORED_UNKNOWN_PREFIXES = List.of(
            "androidx.",
            "android.support.",
            "kotlin.",
            "kotlin_",
            "kotlinx.",
            "kotlinx_",
            "org.jetbrains.",
            "com.google.android.material",
            "com.google.dagger",
            "com.google.guava",
            "com.google.code.gson",
            "com.squareup.okio",
            "com.squareup.okhttp3",
            "com.squareup.retrofit2",
            "com.fasterxml.jackson",
            "io.reactivex",
            "org.apache.",
            "org.slf4j",
            "javax.",
            "jakarta."
    );

    /** 匹配输入依赖列表，返回命中的 SDK 与未命中的未知标识。 */
    public MatchResult match(String platform, List<String> rawDependencies, RuleEngineSnapshot snapshot) {
        Map<String, DetectedSdkVO> matchedMap = new LinkedHashMap<String, DetectedSdkVO>();
        List<String> unknownList = new ArrayList<String>();
        if (rawDependencies == null || rawDependencies.isEmpty()) {
            return new MatchResult(new ArrayList<DetectedSdkVO>(), unknownList);
        }
        for (String rawItem : rawDependencies) {
            if (rawItem == null || rawItem.isBlank()) {
                continue;
            }
            ParsedDependency parsed = parseDependency(rawItem.trim());
            List<SdkCatalogModel> matchedSdks = findMatchingSdks(platform, parsed.name, snapshot.getSdks());
            if (matchedSdks.isEmpty()) {
                if (!shouldIgnoreUnknown(parsed.name)) {
                    unknownList.add(parsed.name);
                }
                continue;
            }
            for (SdkCatalogModel matchedSdk : matchedSdks) {
                if (!matchedMap.containsKey(matchedSdk.getSdkCode())) {
                    DetectedSdkVO vo = buildDetectedSdk(matchedSdk, platform, parsed);
                    matchedMap.put(matchedSdk.getSdkCode(), vo);
                }
            }
        }
        return new MatchResult(new ArrayList<DetectedSdkVO>(matchedMap.values()), unknownList);
    }

    /** 判断未命中的依赖是否为无害基础框架或异常脏 token，避免污染未知 SDK 统计表。 */
    public boolean shouldIgnoreUnknown(String dependencyName) {
        if (dependencyName == null || dependencyName.length() < 3 || dependencyName.length() > 120) {
            return true;
        }
        if (dependencyName.contains(" ") || dependencyName.contains("'") || dependencyName.contains(":")) {
            return true;
        }
        String lowerName = dependencyName.toLowerCase(Locale.ROOT);
        for (String prefix : IGNORED_UNKNOWN_PREFIXES) {
            if (lowerName.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private ParsedDependency parseDependency(String rawItem) {
        int colonIndex = rawItem.lastIndexOf(':');
        if (colonIndex > 0 && colonIndex < rawItem.length() - 1) {
            String candidateVersion = rawItem.substring(colonIndex + 1).trim();
            if (!candidateVersion.isEmpty() && Character.isDigit(candidateVersion.charAt(0))) {
                return new ParsedDependency(rawItem.substring(0, colonIndex).trim(), candidateVersion);
            }
        }
        int atIndex = rawItem.lastIndexOf('@');
        if (atIndex > 0 && atIndex < rawItem.length() - 1) {
            String candidateVersion = rawItem.substring(atIndex + 1).trim();
            if (!candidateVersion.isEmpty() && Character.isDigit(candidateVersion.charAt(0))) {
                return new ParsedDependency(rawItem.substring(0, atIndex).trim(), candidateVersion);
            }
        }
        return new ParsedDependency(rawItem, null);
    }

    private List<SdkCatalogModel> findMatchingSdks(
            String platform, String dependencyName, List<SdkCatalogModel> sdks) {
        String lowerName = dependencyName.toLowerCase(Locale.ROOT);
        List<SdkCatalogModel> matched = new ArrayList<SdkCatalogModel>();
        for (SdkCatalogModel sdk : sdks) {
            if (matchesSdk(platform, lowerName, sdk)) {
                matched.add(sdk);
            }
        }
        return matched;
    }

    private boolean matchesSdk(String platform, String lowerName, SdkCatalogModel sdk) {
        if (lowerName.equals(sdk.getSdkCode().toLowerCase(Locale.ROOT))) {
            return true;
        }
        Map<String, List<String>> fingerprints = sdk.getFingerprints();
        if (fingerprints == null || fingerprints.isEmpty()) {
            return false;
        }
        for (Map.Entry<String, List<String>> entry : fingerprints.entrySet()) {
            if (!isFingerprintKeyAllowedForPlatform(platform, entry.getKey())) {
                continue;
            }
            if (matchesPatternList(lowerName, entry.getValue())) {
                return true;
            }
        }
        return false;
    }

    private boolean isFingerprintKeyAllowedForPlatform(String platform, String key) {
        if (platform == null || platform.isBlank() || key == null) {
            return true;
        }
        if ("flutterPubPackages".equals(key) || "npmPackages".equals(key)) {
            return true;
        }
        if ("ios".equalsIgnoreCase(platform)) {
            return key.startsWith("ios");
        }
        if ("android".equalsIgnoreCase(platform)) {
            return key.startsWith("android");
        }
        return true;
    }

    private boolean matchesPatternList(String lowerName, List<String> patterns) {
        if (patterns == null) {
            return false;
        }
        for (String pattern : patterns) {
            if (pattern == null || pattern.isBlank()) {
                continue;
            }
            String lowerPattern = pattern.toLowerCase(Locale.ROOT);
            if (lowerName.equals(lowerPattern) || lowerName.startsWith(lowerPattern)) {
                return true;
            }
        }
        return false;
    }

    private DetectedSdkVO buildDetectedSdk(SdkCatalogModel sdk, String platform, ParsedDependency parsed) {
        DetectedSdkVO vo = new DetectedSdkVO();
        vo.setSdkCode(sdk.getSdkCode());
        vo.setSdkName(sdk.getSdkName());
        vo.setSdkCategory(sdk.getSdkCategory());
        vo.setMatchedBy(parsed.name);
        vo.setDetectedVersion(parsed.version);
        vo.setAppAdsTxtDomain(sdk.getAppAdsTxtDomain());
        vo.setSkadnetworkIds(sdk.getSkadnetworkIds());
        String minVersion = resolveMinVersion(sdk, platform);
        vo.setMinCompliantVersion(minVersion);
        if (parsed.version != null && minVersion != null) {
            vo.setVersionCompliant(compareSemVer(parsed.version, minVersion) >= 0);
        } else {
            vo.setVersionCompliant(Boolean.TRUE);
        }
        return vo;
    }

    private String resolveMinVersion(SdkCatalogModel sdk, String platform) {
        if (sdk.getMinCompliantVersion() == null || platform == null) {
            return null;
        }
        return sdk.getMinCompliantVersion().get(platform.toLowerCase(Locale.ROOT));
    }

    /** 比较语义化版本号（如 11.2.0 与 10.22.1），返回负数表示 current 低于 required。 */
    public int compareSemVer(String current, String required) {
        int[] currentParts = parseVersionParts(current);
        int[] requiredParts = parseVersionParts(required);
        int maxLen = Math.max(currentParts.length, requiredParts.length);
        for (int i = 0; i < maxLen; i++) {
            int c = i < currentParts.length ? currentParts[i] : 0;
            int r = i < requiredParts.length ? requiredParts[i] : 0;
            if (c != r) {
                return Integer.compare(c, r);
            }
        }
        return 0;
    }

    private int[] parseVersionParts(String version) {
        String core = version.split("[-+]")[0];
        String cleaned = core.replaceAll("[^0-9.]", "");
        if (cleaned.isEmpty()) {
            return new int[] { 0 };
        }
        String[] tokens = cleaned.split("\\.");
        int[] parts = new int[tokens.length];
        for (int i = 0; i < tokens.length; i++) {
            parts[i] = parseIntSafe(tokens[i]);
        }
        return parts;
    }

    private int parseIntSafe(String token) {
        if (token == null || token.isEmpty()) {
            return 0;
        }
        try {
            return Integer.parseInt(token);
        } catch (NumberFormatException ex) {
            return Integer.MAX_VALUE;
        }
    }

    private static final class ParsedDependency {
        private final String name;
        private final String version;

        private ParsedDependency(String name, String version) {
            this.name = name;
            this.version = version;
        }
    }

    @Getter
    public static final class MatchResult {
        private final List<DetectedSdkVO> detectedSdks;
        private final List<String> unknownDependencies;

        public MatchResult(List<DetectedSdkVO> detectedSdks, List<String> unknownDependencies) {
            this.detectedSdks = detectedSdks;
            this.unknownDependencies = unknownDependencies;
        }
    }
}
