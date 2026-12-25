package org.etd.compliance.engine.core;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.constant.RuleConditionField;
import org.etd.compliance.engine.constant.RuleConditionProfile;
import org.etd.compliance.engine.constant.SdkCatalogCode;
import org.etd.compliance.engine.model.RuleDefinitionModel;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.model.RuleValidationResult;
import org.etd.compliance.engine.model.SdkCatalogModel;
import org.etd.compliance.engine.model.SdkKnowledge.VersionRule;

/** 只拦截可由配置直接证明不可达的分支，区分未知标记和已声明但浏览器未覆盖的标记。 */
final class RuleReachability {

    /** 对应管理端 appPackageParser.ts 声明的采集类别。 */
    private static final Set<String> API_CATEGORIES = Set.of("NSPrivacyAccessedAPICategoryUserDefaults",
            "NSPrivacyAccessedAPICategorySystemBootTime", "NSPrivacyAccessedAPICategoryFileTimestamp",
            "NSPrivacyAccessedAPICategoryDiskSpace", "NSPrivacyAccessedAPICategoryActiveKeyboards");

    /** 与浏览器解析器输出的标记编码同步，不能根据数据库中恰好出现的值自动放行。 */
    private static final Set<String> WEB_FLAGS = Set.of(
            "IOS_UIWEBVIEW_REMNANT", "IOS_BITCODE_REMNANT", "IOS_SIMULATOR_ARCH_SLICE", "IOS_GET_TASK_ALLOW_DEBUG",
            "IOS_APS_ENV_DEVELOPMENT", "IOS_EMBEDDED_MOBILEPROVISION_DEV_CERT", "IOS_UI_FILE_SHARING_ENABLED",
            "IOS_ATS_ALLOWS_IN_WEB_CONTENT", "IOS_ATS_EXCEPTION_DOMAINS_HTTP", "IOS_WEAK_TLS_MIN_VERSION",
            "IOS_TRACKING_DOMAINS_MISSING", "IOS_COLLECTED_DATA_TYPES_EMPTY",
            "IOS_PRIVACY_MANIFEST_TRACKING_CONSISTENCY", "IOS_LS_QUERY_SCHEMES_OVER_50",
            "IOS_LAUNCH_STORYBOARD_MISSING", "IOS_REQUIRED_DEVICE_CAP_ARM64_MISSING", "IOS_MISSING_BUNDLE_ICON",
            "IOS_HTTP_URL_IN_BINARY", "IOS_LOCATION_ALWAYS_WITHOUT_WHEN_IN_USE", "IOS_DYNAMIC_FRAMEWORK_NESTED",
            "IOS_ENTITLEMENT_ICLOUD_WITHOUT_CONTAINER", "IOS_BACKGROUND_FETCH_WITHOUT_BG_SCHEDULER",
            "IOS_ATS_ALLOWS_LOCAL_NETWORKING_AUDIT", "IOS_SUPPRESS_STATUS_BAR_OR_IPAD_MULTITASKING",
            "IOS_MIN_SWIFT_OR_BITCODE_DYLIB_RPATH", "IOS_SCHEME_DUPLICATE_OR_SYSTEM_CONFLICT",
            "IOS_SKADNETWORK_IDS_DUPLICATE_OR_INVALID", "IOS_UNIVERSAL_LINK_ASSOCIATED_DOMAINS_FORMAT",
            "ANDROID_TEST_ONLY_ENABLED", "ANDROID_NETSEC_TRUSTS_USER_CA", "ANDROID_NETSEC_CLEARTEXT_PERMITTED",
            "ANDROID_BACKUP_WITHOUT_EXTRACTION_RULES", "ANDROID_BACKUP_WITH_SENSITIVE_SDK",
            "ANDROID_APK_SIGNATURE_V2_MISSING", "ANDROID_USES_FEATURE_REQUIRED_IMPLICIT",
            "ANDROID_REQUEST_LEGACY_EXTERNAL_STORAGE", "ANDROID_LARGE_HEAP_ENABLED",
            "ANDROID_EXPORTED_CONTENT_PROVIDER", "ANDROID_EXPORTED_BROADCAST_RECEIVER", "ANDROID_EXPORTED_SERVICE",
            "ANDROID_EXPORTED_ACTIVITY_DEEP_LINK_VALIDATION", "ANDROID_UNCOMPRESSED_NATIVE_DEBUG_SYMBOLS",
            "ANDROID_SHARED_USER_ID_DEPRECATED", "ANDROID_CLEARTEXT_HTTP_URL_IN_DEX");

    /** 可以通过证据协议提交，但当前浏览器解析器未声明采集能力。 */
    private static final Set<String> EXTERNAL_FLAGS = Set.of(
            "ANDROID_MIN_SDK_TOO_LOW", "ANDROID_LOGCAT_SENSITIVE_LOGGING", "AD_FAILED_RETRY_LOOP",
            "AD_SDK_INIT_BEFORE_CONSENT", "AD_BACKGROUND_REQUEST_OR_SHOW", "REMOTE_CONFIG_REVIEW_SWITCH",
            "IOS_HOT_UPDATE_DYNAMIC_CODE", "HARDCODED_IPV4_ADDRESS", "IOS_HEALTHKIT_FRAMEWORK",
            "ANDROID_HIDDEN_LAUNCHER_ICON", "ANDROID_EXTERNAL_APK_UPDATE_LINK");

    private RuleReachability() {
    }

    static boolean supportsApiCategory(String category) {
        return API_CATEGORIES.contains(category);
    }

    static boolean requiresExternalCollector(String flag) {
        return EXTERNAL_FLAGS.contains(flag);
    }

    static boolean supportsBinaryFlag(String flag) {
        return WEB_FLAGS.contains(flag) || EXTERNAL_FLAGS.contains(flag);
    }

    /** 核对问卷触发条件、平台、最低版本与豁免范围。 */
    static void validate(RuleDefinitionModel rule, RuleConditionProfile profile, RuleEngineSnapshot snapshot,
            RuleValidationResult result) {
        JsonNode condition = rule.getCondition();
        String code = rule.getRuleCode();
        if (condition.has(RuleConditionField.WHEN_QUESTIONNAIRE_TRUE.getCode())
                && condition.path(RuleConditionField.WHEN_QUESTIONNAIRE_TRUE.getCode())
                        .equals(condition.path(RuleConditionField.REQUIRE_QUESTIONNAIRE_TRUE.getCode()))) {
            result.reject(code, "condition.requireQuestionnaireTrue", "触发开关与要求的开关相同，违规分支不可达");
        }
        if (profile == RuleConditionProfile.BOOLEAN_CONFIG_CONFLICT_EXEMPTION
                || profile == RuleConditionProfile.BOOLEAN_CONFIG_CONFLICT_WEB) {
            Set<String> fields = new HashSet<>();
            for (RuleConditionField field : profile.getFields()) {
                if (!fields.add(condition.path(field.getCode()).asText())) {
                    result.reject(code, "condition", "触发条件、例外与核验项必须使用独立证据");
                }
            }
        }
        if (profile == RuleConditionProfile.TRADEMARK_IMPERSONATION_CHECK
                && !condition.path(RuleConditionField.CHECK_TITLE.getCode()).asBoolean()
                && !condition.path(RuleConditionField.CHECK_DESCRIPTION.getCode()).asBoolean()
                && !condition.path(RuleConditionField.CHECK_PACKAGE_NAME.getCode()).asBoolean()) {
            result.reject(code, "condition", "商标检查至少需要开启一个检查范围");
        }
        if (condition.has(RuleConditionField.FLAG_CODE.getCode())) {
            checkBinaryFlag(rule, result);
        }
        if (condition.has(RuleConditionField.UNLESS_FLAG_MARKETS.getCode())) {
            checkExemption(rule, result);
        }
        if (profile == RuleConditionProfile.MIN_SDK_VERSION_CHECK_DETECTED_SDKS
                && ComplianceEngineConstant.SEVERITY_BLOCKER.equals(rule.getSeverity())) {
            result.reject(rule.getRuleCode(), "severity", "全目录版本参考不能配置为阻断");
        }
        if (profile == RuleConditionProfile.MIN_SDK_VERSION_SDK_CODE) {
            checkSdkVersion(rule, snapshot, result);
        }
    }

    /** 只比较无额外前提的布尔约束，避免将针对不同人群的规则误报为冲突。 */
    static void checkOpposingFlags(List<RuleDefinitionModel> rules, RuleValidationResult result) {
        Map<String, List<RuleDefinitionModel>> required = new HashMap<>();
        Map<String, List<RuleDefinitionModel>> forbidden = new HashMap<>();
        for (RuleDefinitionModel rule : rules) {
            JsonNode condition = rule.getCondition();
            if (!ComplianceEngineConstant.EVAL_BOOLEAN_CONFIG_CONFLICT.equals(rule.getEvaluatorType())
                    || condition == null || condition.size() != 1 || rule.getPlatform() == null
                    || !RuleConditionValidator.validMarkets(rule.getTargetMarkets())) {
                continue;
            }
            String positive = condition.path(RuleConditionField.REQUIRE_QUESTIONNAIRE_TRUE.getCode()).textValue();
            String negative = condition.path(RuleConditionField.FORBIDDEN_TRUE_FLAG.getCode()).textValue();
            if (positive != null) {
                required.computeIfAbsent(positive, key -> new ArrayList<>()).add(rule);
            } else if (negative != null) {
                forbidden.computeIfAbsent(negative, key -> new ArrayList<>()).add(rule);
            }
        }
        for (String flag : required.keySet()) {
            if (forbidden.containsKey(flag)) {
                checkOverlap(flag, required.get(flag), forbidden.get(flag), result);
            }
        }
    }

    private static void checkOverlap(String flag, List<RuleDefinitionModel> required, List<RuleDefinitionModel> forbidden,
            RuleValidationResult result) {
        for (RuleDefinitionModel positive : required) {
            for (RuleDefinitionModel negative : forbidden) {
                boolean samePlatform = positive.getPlatform().equals(negative.getPlatform())
                        || ComplianceEngineConstant.PLATFORM_BOTH.equals(positive.getPlatform())
                        || ComplianceEngineConstant.PLATFORM_BOTH.equals(negative.getPlatform());
                boolean sameMarket = positive.getTargetMarkets().contains(ComplianceEngineConstant.MARKET_GLOBAL)
                        || negative.getTargetMarkets().contains(ComplianceEngineConstant.MARKET_GLOBAL)
                        || !Collections.disjoint(positive.getTargetMarkets(), negative.getTargetMarkets());
                if (samePlatform && sameMarket) {
                    result.reject(positive.getRuleCode(), "condition.requireQuestionnaireTrue",
                            "与 " + negative.getRuleCode() + " 在相同适用范围内对 " + flag + " 的要求相反");
                }
            }
        }
    }

    private static void checkBinaryFlag(RuleDefinitionModel rule, RuleValidationResult result) {
        String flag = rule.getCondition().path(RuleConditionField.FLAG_CODE.getCode()).asText();
        if (flag.startsWith("IOS_") && !ComplianceEngineConstant.PLATFORM_IOS.equals(rule.getPlatform())
                || flag.startsWith("ANDROID_") && !ComplianceEngineConstant.PLATFORM_ANDROID.equals(rule.getPlatform())) {
            result.reject(rule.getRuleCode(), "condition.flagCode", "标记与规则平台不一致");
        }
        if (requiresExternalCollector(flag)) {
            result.warn(rule.getRuleCode(), "condition.flagCode", "管理端解析器未覆盖 " + flag + "，需核对外部采集能力");
        }
    }

    private static void checkExemption(RuleDefinitionModel rule, RuleValidationResult result) {
        List<String> markets = rule.getTargetMarkets();
        if (markets == null || markets.contains(ComplianceEngineConstant.MARKET_GLOBAL)) {
            return;
        }
        for (JsonNode market : rule.getCondition().path(RuleConditionField.UNLESS_FLAG_MARKETS.getCode())) {
            if (!markets.contains(market.asText())) {
                result.reject(rule.getRuleCode(), "condition.unlessFlagMarkets", "豁免市场超出规则适用范围");
                return;
            }
        }
    }

    private static void checkSdkVersion(RuleDefinitionModel rule, RuleEngineSnapshot snapshot, RuleValidationResult result) {
        String sdkCode = rule.getCondition().path(RuleConditionField.SDK_CODE.getCode()).asText();
        SdkCatalogModel sdk = snapshot.getSdkByCode().get(sdkCode);
        if (sdk == null) {
            return;
        }
        String platform = rule.getPlatform();
        boolean both = ComplianceEngineConstant.PLATFORM_BOTH.equals(platform);
        boolean comparable = false;
        for (VersionRule version : sdk.getVersionRules()) {
            if (!both && !platform.equals(version.platform())) {
                continue;
            }
            if (SdkCatalogCode.BASELINE.equals(version.ruleKind())) {
                if (ComplianceEngineConstant.SEVERITY_BLOCKER.equals(rule.getSeverity())) {
                    result.reject(rule.getRuleCode(), "severity", "引用目录参考版本的规则不能配置为阻断");
                }
                comparable = true;
            }
            if (SdkCatalogCode.STORE_MINIMUM.equals(version.ruleKind())) {
                comparable = true;
            }
        }
        if (comparable) {
            return;
        }
        result.reject(rule.getRuleCode(), "condition.sdkCode", "引用的 SDK 在适用平台没有可比较的最低版本");
    }
}
