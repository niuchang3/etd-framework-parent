package org.etd.compliance.engine.core;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import lombok.Getter;
import org.etd.compliance.engine.constant.CollectionStatus;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.constant.EvidenceCode;
import org.etd.compliance.engine.constant.SdkCatalogCode;
import org.etd.compliance.engine.controller.vo.DetectedSdkVO;
import org.etd.compliance.engine.model.AppleSdkList;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.model.ScanEvidence;
import org.etd.compliance.engine.model.ScanFacts;
import org.etd.compliance.engine.model.SdkCatalogModel;
import org.etd.compliance.engine.model.SdkKnowledge.Fingerprint;
import org.etd.compliance.engine.model.SdkKnowledge.Policy;
import org.etd.compliance.engine.model.SdkKnowledge.VersionRule;
import org.springframework.stereotype.Component;

/** 按平台和渠道匹配模块指纹，比较固定数字版本与有效门槛。 */
@Component
public class SdkFingerprintMatcher {

    private static final String MODULE_CODE = "MODULE_CODE";
    private static final Pattern GRADLE_COORDINATE = Pattern.compile("[A-Za-z0-9_.-]+:[A-Za-z0-9_.-]+");
    private static final Pattern FIXED_VERSION = Pattern.compile("[0-9]{1,9}(?:\\.[0-9]{1,9})*");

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

    /** 对本构建有效观测按采集渠道消歧。多个渠道提供相同值时不猜测来源。 */
    public MatchResult match(ScanFacts facts, RuleEngineSnapshot snapshot) {
        String channel = null;
        for (ScanEvidence item : facts.getEvidence().getObservations()) {
            if (!item.currentBuild() || item.evidenceCode() != EvidenceCode.RAW_DEPENDENCIES
                    || item.collectionStatus() != CollectionStatus.COMPLETE) {
                continue;
            }
            String current = channel(item);
            if (!current.isEmpty()) {
                channel = current;
            }
        }
        MatchResult result = match(facts.getPlatform(), facts.getRawDependencies(), snapshot, channel);
        if (ComplianceEngineConstant.PLATFORM_IOS.equals(facts.getPlatform())) {
            attachAppleRequirements(result, snapshot, facts.getSdkManifestFiles());
        }
        return result;
    }

    private void attachAppleRequirements(MatchResult result, RuleEngineSnapshot snapshot, Map<String, String> files) {
        for (DetectedSdkVO module : result.getDetectedSdks()) {
            for (AppleSdkList.Entry entry : snapshot.getAppleList().entries()) {
                if (entry.sdkCode().equals(module.getSdkCode())) {
                    module.setAppleRequirement(entry.officialName());
                    break;
                }
            }
            if (files != null && SdkCatalogCode.FRAMEWORK.equals(module.getEcosystem())) {
                Map<String, String> paths = new LinkedHashMap<>();
                for (Map.Entry<String, String> item : files.entrySet()) {
                    String folder = item.getKey();
                    if (folder.endsWith("/" + module.getIdentifier() + ".framework")) {
                        String expected = folder + "/PrivacyInfo.xcprivacy";
                        paths.put(folder, expected.equals(item.getValue()) ? expected : "");
                    }
                }
                module.setManifestFiles(paths);
            }
        }
    }

    /** 渠道来自协议范围，文件名只定位证据，不参与 SDK 识别。 */
    private String channel(ScanEvidence item) {
        return switch (item.collectionScope()) {
            case IPA, XCARCHIVE -> SdkCatalogCode.FRAMEWORK;
            case NPM, NPM_LOCK -> SdkCatalogCode.NPM;
            case UNITY_LOCK, UNITY_MANIFEST -> SdkCatalogCode.UNITY;
            case FLUTTER -> SdkCatalogCode.FLUTTER;
            case COCOAPODS, SWIFT_PM -> SdkCatalogCode.POD;
            case GRADLE_RUNTIME -> SdkCatalogCode.GRADLE;
            default -> "";
        };
    }

    /** 匹配没有渠道上下文的手工依赖。 */
    public MatchResult match(String platform, List<String> rawDependencies, RuleEngineSnapshot snapshot) {
        return match(platform, rawDependencies, snapshot, null);
    }

    /** 用生产匹配逻辑逐项回放基准，不把同名多命中或版本推测计入覆盖。 */
    public List<String> coveredAppleModules(RuleEngineSnapshot snapshot) {
        List<String> covered = new ArrayList<>();
        for (AppleSdkList.Entry entry : snapshot.getAppleList().entries()) {
            List<String> sample = List.of(entry.identifier());
            MatchResult result = match(ComplianceEngineConstant.PLATFORM_IOS, sample, snapshot, SdkCatalogCode.FRAMEWORK);
            if (result.detectedSdks.size() == 1 && entry.sdkCode().equals(result.detectedSdks.getFirst().getSdkCode())
                    && result.detectedSdks.getFirst().getDetectedVersion() == null) {
                covered.add(entry.sdkCode());
            }
        }
        return List.copyOf(covered);
    }

    private MatchResult match(String platform, List<String> rawDependencies, RuleEngineSnapshot snapshot, String channel) {
        Map<String, DetectedSdkVO> matched = new LinkedHashMap<>();
        MatchResult result = new MatchResult();
        if (rawDependencies == null) {
            return result;
        }
        for (String raw : rawDependencies) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            ParsedDependency parsed = parseDependency(raw.trim(), snapshot);
            List<Hit> hits = candidates(platform, parsed.name, snapshot, channel);
            if (hits.size() == 1) {
                Hit hit = hits.getFirst();
                addMatch(platform, hit.module(), hit.fingerprint(), parsed, matched, result.versions);
            } else if (!hits.isEmpty()) {
                List<String> codes = hits.stream().map(Hit::code).toList();
                result.ambiguousDependencies.put(raw, codes);
            } else if (!shouldIgnoreUnknown(parsed.name)) {
                result.unknownDependencies.add(parsed.name);
            }
        }
        markUnresolvedModules(result.versions, matched, snapshot);
        result.detectedSdks.addAll(matched.values());
        return result;
    }

    /** 精确标识优先，其次取最长命名空间；同等级多模块保留为候选。 */
    private List<Hit> candidates(String platform, String name, RuleEngineSnapshot snapshot, String channel) {
        List<Hit> matches = new ArrayList<>();
        int best = -1;
        for (SdkCatalogModel module : snapshot.getSdks()) {
            Fingerprint fp = matchFingerprint(platform, name, module, channel);
            if (fp == null) {
                continue;
            }
            int rank = fp.identifier().length();
            if (SdkCatalogCode.EXACT.equals(fp.matchMode())) {
                rank = fp.identifier().equals(name) ? Integer.MAX_VALUE : Integer.MAX_VALUE - 1;
            }
            if (rank > best) {
                matches.clear();
                best = rank;
            }
            if (rank == best) {
                Hit hit = new Hit(module, fp);
                matches.add(hit);
            }
        }
        return matches;
    }

    private record Hit(SdkCatalogModel module, Fingerprint fingerprint) {
        String code() {
            return module.getSdkCode();
        }
    }

    /** 已确认的旧版本优先。不同原生模块各自需要版本，桥接库及类名前缀仅用于识别。 */
    private void markUnresolvedModules(List<DependencyVersion> versions, Map<String, DetectedSdkVO> matched,
            RuleEngineSnapshot snapshot) {
        for (DependencyVersion observation : versions) {
            DetectedSdkVO sdk = matched.get(observation.sdkCode());
            if (observation.compliant() != null || !Boolean.TRUE.equals(sdk.getVersionCompliant())) {
                continue;
            }
            SdkCatalogModel model = snapshot.getSdkByCode().get(observation.sdkCode());
            if (model != null && hasCoordinate(model, observation.dependency())) {
                sdk.setVersionCompliant(null);
            }
        }
    }

    private void addMatch(String platform, SdkCatalogModel matchedSdk, Fingerprint hit, ParsedDependency parsed,
            Map<String, DetectedSdkVO> matchedMap, List<DependencyVersion> versions) {
        ParsedDependency nativeItem = nativeDependency(hit, parsed);
        DetectedSdkVO existing = matchedMap.get(matchedSdk.getSdkCode());
        if (existing == null) {
            existing = buildDetectedSdk(matchedSdk, platform, parsed, hit);
            matchedMap.put(matchedSdk.getSdkCode(), existing);
        }
        recordVersion(existing, nativeItem.version);
        if (existing.getMinCompliantVersion() != null) {
            DependencyVersion version = describeVersion(existing, nativeItem);
            versions.add(version);
        }
    }

    /** 桥接库版本不等于其打包的原生依赖版本。Gradle 和 META-INF 中同一坐标使用同一身份。 */
    private ParsedDependency nativeDependency(Fingerprint hit, ParsedDependency parsed) {
        String coordinate = parsed.name;
        if (SdkCatalogCode.META_INF.equals(hit.ecosystem())) {
            coordinate = coordinate.replaceFirst("_", ":");
        }
        String version = parsed.version;
        if (SdkCatalogCode.WRAPPERS.contains(hit.ecosystem()) || SdkCatalogCode.MANIFEST.equals(hit.ecosystem())
                || version != null && !FIXED_VERSION.matcher(version).matches()) {
            version = null;
        }
        return new ParsedDependency(coordinate, version);
    }

    private boolean hasCoordinate(SdkCatalogModel module, String name) {
        for (Fingerprint fingerprint : module.getFingerprints()) {
            if (SdkCatalogCode.GRADLE.equals(fingerprint.ecosystem()) && fingerprint.identifier().equalsIgnoreCase(name)) {
                return true;
            }
        }
        return false;
    }

    private DependencyVersion describeVersion(DetectedSdkVO sdk, ParsedDependency parsed) {
        String minimum = sdk.getMinCompliantVersion();
        Boolean compliant = parsed.version == null ? null : compareSemVer(parsed.version, minimum) >= 0;
        return new DependencyVersion(sdk.getSdkCode(), parsed.name, parsed.version, minimum, compliant);
    }

    /** 判断未命中的依赖是否为无害基础框架或异常脏 token，避免污染未知 SDK 统计表。 */
    public boolean shouldIgnoreUnknown(String dependencyName) {
        if (dependencyName == null || dependencyName.length() < 3 || dependencyName.length() > 120) {
            return true;
        }
        if (dependencyName.contains(" ") || dependencyName.contains("'") || dependencyName.contains(":")
                && !GRADLE_COORDINATE.matcher(dependencyName).matches()) {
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

    private ParsedDependency parseDependency(String rawItem, RuleEngineSnapshot snapshot) {
        if (rawItem.startsWith("META-INF/")) {
            rawItem = rawItem.substring("META-INF/".length()).replaceFirst("\\.version(?=:|$)", "");
        }
        rawItem = frameworkName(rawItem);
        int colonIndex = rawItem.lastIndexOf(':');
        if (colonIndex > 0 && colonIndex < rawItem.length() - 1) {
            String candidateVersion = rawItem.substring(colonIndex + 1).trim();
            String name = rawItem.substring(0, colonIndex).trim();
            if (!candidateVersion.isEmpty() && Character.isDigit(candidateVersion.charAt(0))) {
                return new ParsedDependency(name, candidateVersion);
            }
            if (name.contains(":") || isKnownIdentifier(name, snapshot)) {
                return new ParsedDependency(name, null);
            }
        }
        int atIndex = rawItem.lastIndexOf('@');
        if (atIndex > 0 && atIndex < rawItem.length() - 1) {
            String candidateVersion = rawItem.substring(atIndex + 1).trim();
            String name = rawItem.substring(0, atIndex).trim();
            if (!candidateVersion.isEmpty() && Character.isDigit(candidateVersion.charAt(0))) {
                return new ParsedDependency(name, candidateVersion);
            }
            if (isKnownIdentifier(name, snapshot)) {
                return new ParsedDependency(name, null);
            }
        }
        return new ParsedDependency(rawItem, null);
    }

    private String frameworkName(String item) {
        int start = item.lastIndexOf('/') + 1;
        String file = item.substring(start);
        int version = file.indexOf(':');
        String base = version < 0 ? file : file.substring(0, version);
        if (base.endsWith(".framework") || base.endsWith(".xcframework")) {
            return file.substring(0, base.lastIndexOf('.')) + file.substring(base.length());
        }
        return item;
    }

    /** 区分无版本的 Gradle 坐标和包含版本范围的已知模块。 */
    private boolean isKnownIdentifier(String name, RuleEngineSnapshot snapshot) {
        for (SdkCatalogModel sdk : snapshot.getSdks()) {
            if (sdk.getSdkCode().equalsIgnoreCase(name)) {
                return true;
            }
            for (Fingerprint fp : sdk.getFingerprints()) {
                if (SdkCatalogCode.EXACT.equals(fp.matchMode()) && fp.identifier().equalsIgnoreCase(name)) {
                    return true;
                }
            }
        }
        return false;
    }

    private Fingerprint matchFingerprint(String platform, String name, SdkCatalogModel module, String channel) {
        boolean supported = false;
        Fingerprint prefix = null;
        for (Fingerprint fp : module.getFingerprints()) {
            if (!ComplianceEngineConstant.PLATFORM_BOTH.equals(fp.platform()) && !fp.platform().equalsIgnoreCase(platform)) {
                continue;
            }
            if (channel != null && !channel.isEmpty() && !channel.equals(fp.ecosystem())) {
                continue;
            }
            supported = true;
            String id = fp.identifier();
            if (SdkCatalogCode.EXACT.equals(fp.matchMode())) {
                boolean exactCase = SdkCatalogCode.WRAPPERS.contains(fp.ecosystem());
                if (id.equals(name) || !exactCase && id.equalsIgnoreCase(name)) {
                    return fp;
                }
            }
            if (SdkCatalogCode.NAMESPACE.equals(fp.matchMode()) && withinNamespace(name, id)
                    && (prefix == null || id.length() > prefix.identifier().length())) {
                prefix = fp;
            }
        }
        if (supported && (channel == null || channel.isEmpty()) && name.equalsIgnoreCase(module.getSdkCode())) {
            return new Fingerprint(platform, MODULE_CODE, SdkCatalogCode.EXACT, module.getSdkCode(), null);
        }
        return prefix;
    }

    private boolean withinNamespace(String name, String id) {
        if (!name.regionMatches(true, 0, id, 0, id.length())) {
            return false;
        }
        return name.length() == id.length() || id.endsWith(".") || name.charAt(id.length()) == '.';
    }

    private DetectedSdkVO buildDetectedSdk(SdkCatalogModel sdk, String platform, ParsedDependency parsed, Fingerprint hit) {
        DetectedSdkVO vo = new DetectedSdkVO();
        vo.setProductName(sdk.getProductName());
        vo.setEcosystem(hit.ecosystem());
        vo.setIdentifier(hit.identifier());
        vo.setSdkCode(sdk.getSdkCode());
        vo.setSdkName(sdk.getSdkName());
        vo.setSdkCategory(sdk.getSdkCategory());
        vo.setMatchedBy(parsed.name);
        List<String> networks = new ArrayList<>();
        for (Policy policy : sdk.getPolicies()) {
            if (!ComplianceEngineConstant.PLATFORM_BOTH.equals(policy.platform())
                    && !policy.platform().equalsIgnoreCase(platform)) {
                continue;
            }
            if (SdkCatalogCode.APP_ADS_TXT.equals(policy.policyKind())) {
                vo.setAppAdsTxtDomain(policy.policyValue());
            } else if (SdkCatalogCode.SKADNETWORK.equals(policy.policyKind())) {
                networks.add(policy.policyValue());
            }
        }
        vo.setSkadnetworkIds(networks);
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        VersionRule minimum = minimum(sdk, platform, today);
        if (minimum != null) {
            vo.setMinCompliantVersion(minimum.versionValue());
            vo.setVersionKind(minimum.ruleKind());
        }
        return vo;
    }

    /** 逐版本保留已知值。只要存在低于门槛的版本，顺序不能改变判定。 */
    private void recordVersion(DetectedSdkVO sdk, String version) {
        if (version == null || version.isBlank()) {
            return;
        }
        sdk.getDetectedVersions().add(version);
        if (sdk.getDetectedVersion() == null || compareSemVer(version, sdk.getDetectedVersion()) < 0) {
            sdk.setDetectedVersion(version);
        }
        if (sdk.getMinCompliantVersion() != null) {
            boolean meetsMinimum = compareSemVer(sdk.getDetectedVersion(), sdk.getMinCompliantVersion()) >= 0;
            sdk.setVersionCompliant(meetsMinimum && sdk.getDetectedVersions().size() > 1 ? null : meetsMinimum);
        }
    }

    /** 按核对日选择生效门槛，商店要求优先，推荐、认证和厂商停止支持只供查阅。 */
    static VersionRule minimum(SdkCatalogModel module, String platform, LocalDate date) {
        VersionRule baseline = null;
        for (VersionRule rule : module.getVersionRules()) {
            if (!rule.platform().equalsIgnoreCase(platform)
                    || rule.effectiveFrom() != null && date.isBefore(rule.effectiveFrom())
                    || rule.effectiveUntil() != null && !date.isBefore(rule.effectiveUntil())) {
                continue;
            }
            if (SdkCatalogCode.STORE_MINIMUM.equals(rule.ruleKind())) {
                return rule;
            }
            if (SdkCatalogCode.BASELINE.equals(rule.ruleKind())) {
                baseline = rule;
            }
        }
        return baseline;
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

    /**
     * 单个依赖坐标的版本观测，保留同一 SDK 的不同模块，不从报告文案反解。
     * @param sdkCode SDK 编码
     * @param dependency 去除版本后的依赖标识
     * @param version 实际版本，可能缺失
     * @param minimum 本平台的最低版本
     * @param compliant 版本是否达标，缺失时为 null
     */
    public record DependencyVersion(String sdkCode, String dependency, String version, String minimum, Boolean compliant) {
    }

    @Getter
    public static final class MatchResult {
        private final List<DetectedSdkVO> detectedSdks = new ArrayList<>();
        private final List<String> unknownDependencies = new ArrayList<>();
        private final Map<String, List<String>> ambiguousDependencies = new LinkedHashMap<>();
        private final List<DependencyVersion> versions = new ArrayList<>();
    }
}
