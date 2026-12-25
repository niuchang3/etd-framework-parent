package org.etd.compliance.engine.core;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.constant.SdkCatalogCode;
import org.etd.compliance.engine.model.AppleSdkList;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.model.RuleValidationResult;
import org.etd.compliance.engine.model.SdkCatalogModel;
import org.etd.compliance.engine.model.SdkKnowledge.Dependency;
import org.etd.compliance.engine.model.SdkKnowledge.Fingerprint;
import org.etd.compliance.engine.model.SdkKnowledge.Policy;
import org.etd.compliance.engine.model.SdkKnowledge.Practice;
import org.etd.compliance.engine.model.SdkKnowledge.Source;
import org.etd.compliance.engine.model.SdkKnowledge.VersionRule;

/** 发布前检查模块档案，来源只允许在当前模块内引用。 */
final class SdkCatalogValidator {
    private static final Set<String> NATIVE = Set.of(ComplianceEngineConstant.PLATFORM_IOS,
            ComplianceEngineConstant.PLATFORM_ANDROID);

    private static final Set<String> APPLE_POLICIES = Set.of(SdkCatalogCode.REQUIRED_REASON,
            SdkCatalogCode.SKADNETWORK, SdkCatalogCode.TRACKING_DOMAIN);

    private SdkCatalogValidator() {
    }

    static void validate(RuleEngineSnapshot snapshot, RuleValidationResult result) {
        validateAppleList(snapshot, result);
        Set<String> codes = new HashSet<>();
        for (SdkCatalogModel sdk : snapshot.getSdks()) {
            String code = sdk.getSdkCode();
            if (blank(code) || !codes.add(code) || blank(sdk.getSdkCategory()) || blank(sdk.getSdkName())
                    || blank(sdk.getProductCode()) || blank(sdk.getProductName()) || blank(sdk.getVendor())
                    || !RuleTextValidator.isOfficialLink(sdk.getWebsite())) {
                result.reject(code, "productCode", "模块重复、产品失效或厂商资料不完整");
            }
            Set<String> sources = validateSources(sdk, snapshot.getLoadedAt(), result);
            validateFingerprints(sdk, sources, result);
            validateVersions(sdk, sources, result);
            validateDependencies(sdk, snapshot.getSdkByCode(), sources, result);
            validateDisclosures(sdk, sources, result);
        }
    }

    private static void validateAppleList(RuleEngineSnapshot snapshot, RuleValidationResult result) {
        AppleSdkList list = snapshot.getAppleList();
        if (list == null || blank(list.edition()) || !RuleTextValidator.isOfficialLink(list.sourceUrl())
                || list.verifiedAt().isAfter(snapshot.getLoadedAt()) || list.expectedCount() <= 0
                || list.entries().size() != list.expectedCount()) {
            result.reject("appleLists", "expectedCount", "Apple 指定清单缺失、条数不符或核对信息无效");
            return;
        }
        Set<String> labels = new HashSet<>();
        Set<String> codes = new HashSet<>();
        for (AppleSdkList.Entry item : list.entries()) {
            if (item == null || blank(item.officialName()) || !labels.add(item.officialName()) || blank(item.identifier())
                    || blank(item.sdkCode()) || !codes.add(item.sdkCode()) || !hasAppleSource(snapshot, item)) {
                result.reject(list.edition(), "appleLists", "Apple 条目重复、缺少关联模块或对应官方来源");
            }
        }
    }

    private static boolean hasAppleSource(RuleEngineSnapshot snapshot, AppleSdkList.Entry item) {
        SdkCatalogModel module = snapshot.getSdkByCode().get(item.sdkCode());
        if (module == null) {
            return false;
        }
        for (Source source : module.getSources()) {
            if (SdkCatalogCode.APPLE_SOURCE.equals(source.sourceCode())
                    && snapshot.getAppleList().sourceUrl().equals(source.url())) {
                return true;
            }
        }
        return false;
    }

    private static Set<String> validateSources(SdkCatalogModel sdk, Instant now, RuleValidationResult result) {
        Set<String> codes = new HashSet<>();
        for (Source source : sdk.getSources()) {
            if (blank(source.sourceCode()) || !codes.add(source.sourceCode())
                    || source.verifiedAt() == null || source.verifiedAt().isAfter(now)
                    || source.applicableVersion() != null && !RuleConditionValidator.validVersion(source.applicableVersion())
                    || !RuleTextValidator.isOfficialLink(source.url())) {
                result.reject(sdk.getSdkCode(), "sources", "资料来源重复、非 HTTPS 或核实时间无效");
            }
        }
        return codes;
    }

    private static void validateFingerprints(SdkCatalogModel sdk, Set<String> sources, RuleValidationResult result) {
        if (sdk.getFingerprints().isEmpty()) {
            result.reject(sdk.getSdkCode(), "fingerprints", "模块缺少可用指纹");
        }
        for (Fingerprint fp : sdk.getFingerprints()) {
            boolean namespace = SdkCatalogCode.NAMESPACE.equals(fp.matchMode());
            if (!sources.contains(fp.sourceCode()) || blank(fp.identifier()) || !validEcosystem(fp)
                    || !namespace && !SdkCatalogCode.EXACT.equals(fp.matchMode())
                    || namespace && !SdkCatalogCode.MANIFEST.equals(fp.ecosystem())
                    && !SdkCatalogCode.META_PREFIX.equals(fp.ecosystem())) {
                result.reject(sdk.getSdkCode(), "fingerprints", "指纹来源、平台、渠道或匹配方式无效");
            }
        }
    }

    private static boolean validEcosystem(Fingerprint fp) {
        if (blank(fp.platform()) || blank(fp.ecosystem())) {
            return false;
        }
        if (SdkCatalogCode.WRAPPERS.contains(fp.ecosystem())) {
            return RuleConfigurationValidator.PLATFORMS.contains(fp.platform());
        }
        return ComplianceEngineConstant.PLATFORM_IOS.equals(fp.platform()) && SdkCatalogCode.IOS.contains(fp.ecosystem())
                || ComplianceEngineConstant.PLATFORM_ANDROID.equals(fp.platform())
                && SdkCatalogCode.ANDROID.contains(fp.ecosystem());
    }

    private static void validateVersions(SdkCatalogModel sdk, Set<String> sources, RuleValidationResult result) {
        List<VersionRule> rules = sdk.getVersionRules();
        for (int i = 0; i < rules.size(); i++) {
            VersionRule rule = rules.get(i);
            if (!sources.contains(rule.sourceCode()) || blank(rule.platform()) || !NATIVE.contains(rule.platform())
                    || blank(rule.ruleKind()) || !SdkCatalogCode.VERSION_KINDS.contains(rule.ruleKind())
                    || !RuleConditionValidator.validVersion(rule.versionValue()) || blank(rule.scope())
                    || !before(rule.effectiveFrom(), rule.effectiveUntil())) {
                result.reject(sdk.getSdkCode(), "versionRules", "版本来源、平台、场景、版本号或生效区间无效");
                continue;
            }
            if (!SdkCatalogCode.BASELINE.equals(rule.ruleKind()) && !SdkCatalogCode.STORE_MINIMUM.equals(rule.ruleKind())) {
                continue;
            }
            for (int j = 0; j < i; j++) {
                VersionRule prior = rules.get(j);
                if (rule.platform().equals(prior.platform()) && rule.ruleKind().equals(prior.ruleKind())
                        && before(rule.effectiveFrom(), prior.effectiveUntil())
                        && before(prior.effectiveFrom(), rule.effectiveUntil())) {
                    result.reject(sdk.getSdkCode(), "versionRules", "同一平台同类门槛的有效期重叠");
                }
            }
        }
    }

    private static boolean before(LocalDate start, LocalDate end) {
        return start == null || end == null || start.isBefore(end);
    }

    private static void validateDependencies(SdkCatalogModel sdk, Map<String, SdkCatalogModel> modules,
            Set<String> sources, RuleValidationResult result) {
        for (Dependency link : sdk.getDependencies()) {
            if (!sources.contains(link.sourceCode()) || blank(link.targetCode())
                    || sdk.getSdkCode().equals(link.targetCode()) || !modules.containsKey(link.targetCode())
                    || blank(link.platform()) || !RuleConfigurationValidator.PLATFORMS.contains(link.platform())
                    || blank(link.relation()) || !SdkCatalogCode.RELATIONS.contains(link.relation())
                    || blank(link.conditionText())) {
                result.reject(sdk.getSdkCode(), "dependencies", "依赖目标、来源、平台或引入条件无效");
            }
        }
    }

    private static void validateDisclosures(SdkCatalogModel sdk, Set<String> sources, RuleValidationResult result) {
        for (Practice item : sdk.getPractices()) {
            if (!sources.contains(item.sourceCode()) || blank(item.platform()) || !NATIVE.contains(item.platform())
                    || blank(item.dataType()) || item.collected() == null || blank(item.conditionText())
                    || blank(item.activation()) || !SdkCatalogCode.ACTIVATIONS.contains(item.activation())
                    || item.purposes() == null || item.purposes().stream().anyMatch(SdkCatalogValidator::blank)) {
                result.reject(sdk.getSdkCode(), "practices", "数据行为、用途、适用平台或来源无效");
            }
        }
        Set<String> sellerPlatforms = new HashSet<>();
        for (Policy policy : sdk.getPolicies()) {
            if (!sources.contains(policy.sourceCode()) || blank(policy.policyValue()) || blank(policy.conditionText())
                    || blank(policy.platform()) || !RuleConfigurationValidator.PLATFORMS.contains(policy.platform())
                    || blank(policy.policyKind()) || !SdkCatalogCode.POLICY_KINDS.contains(policy.policyKind())
                    || policy.reasonCodes() == null || policy.reasonCodes().stream().anyMatch(SdkCatalogValidator::blank)
                    || SdkCatalogCode.REQUIRED_REASON.equals(policy.policyKind()) && policy.reasonCodes().isEmpty()) {
                result.reject(sdk.getSdkCode(), "policies", "申报要求、条件、平台或来源无效");
                continue;
            }
            if (SdkCatalogCode.APP_ADS_TXT.equals(policy.policyKind())) {
                if (!sellerPlatforms.add(policy.platform()) || sellerPlatforms.size() > 1
                        && sellerPlatforms.contains(ComplianceEngineConstant.PLATFORM_BOTH)) {
                    result.reject(sdk.getSdkCode(), "policies", "同一平台存在多个授权卖家域名");
                }
            } else if (APPLE_POLICIES.contains(policy.policyKind())
                    && !ComplianceEngineConstant.PLATFORM_IOS.equals(policy.platform())) {
                result.reject(sdk.getSdkCode(), "policies", "Apple 申报要求只能用于 iOS");
            }
        }
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
