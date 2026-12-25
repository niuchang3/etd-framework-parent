package org.etd.compliance.engine.evaluator;

import static org.etd.compliance.engine.constant.ComplianceEngineConstant.EVAL_AAB_BASE_SIZE_LIMIT;
import static org.etd.compliance.engine.constant.ComplianceEngineConstant.EVAL_AD_COPY_POLICY_CHECK;
import static org.etd.compliance.engine.constant.ComplianceEngineConstant.EVAL_AD_ID_POLICY_CHECK;
import static org.etd.compliance.engine.constant.ComplianceEngineConstant.EVAL_AD_LANDING_PAGE_PROBE;
import static org.etd.compliance.engine.constant.ComplianceEngineConstant.EVAL_ANDROID_FGS_MATCH;
import static org.etd.compliance.engine.constant.ComplianceEngineConstant.EVAL_APP_ADS_TXT_CROSS_CHECK;
import static org.etd.compliance.engine.constant.ComplianceEngineConstant.EVAL_DEEP_LINK_PROBE;
import static org.etd.compliance.engine.constant.ComplianceEngineConstant.EVAL_FAMILIES_ADS_WHITELIST;
import static org.etd.compliance.engine.constant.ComplianceEngineConstant.EVAL_IOS_LOCAL_NETWORK;
import static org.etd.compliance.engine.constant.ComplianceEngineConstant.EVAL_METADATA_PROMOTIONAL_CHECK;
import static org.etd.compliance.engine.constant.ComplianceEngineConstant.EVAL_MIN_IOS_OS_VERSION;
import static org.etd.compliance.engine.constant.ComplianceEngineConstant.EVAL_MIN_IOS_SDK;
import static org.etd.compliance.engine.constant.ComplianceEngineConstant.EVAL_MISSING_ENTITLEMENT;
import static org.etd.compliance.engine.constant.ComplianceEngineConstant.EVAL_MISSING_SKADNETWORK;
import static org.etd.compliance.engine.constant.ComplianceEngineConstant.EVAL_NATIVE_LIB_CHECK;
import static org.etd.compliance.engine.constant.ComplianceEngineConstant.EVAL_PLIST_DESCRIPTION_QUALITY;
import static org.etd.compliance.engine.constant.ComplianceEngineConstant.EVAL_PRIVACY_ENTITY_CONSISTENCY;
import static org.etd.compliance.engine.constant.ComplianceEngineConstant.EVAL_PRIVACY_POLICY_PROBE;
import static org.etd.compliance.engine.constant.ComplianceEngineConstant.EVAL_PRIVACY_POLICY_SDK_CONSISTENCY;
import static org.etd.compliance.engine.constant.ComplianceEngineConstant.EVAL_PRIVACY_SANDBOX_ADATTRIBUTION;
import static org.etd.compliance.engine.constant.ComplianceEngineConstant.EVAL_PROMINENT_DISCLOSURE;
import static org.etd.compliance.engine.constant.ComplianceEngineConstant.EVAL_PUSH_NOTIFICATION_PERM;
import static org.etd.compliance.engine.constant.ComplianceEngineConstant.EVAL_REGIONAL_EXTERNAL_PAYMENT;
import static org.etd.compliance.engine.constant.ComplianceEngineConstant.EVAL_REQUIRED_REASON_API_CHECK;
import static org.etd.compliance.engine.constant.ComplianceEngineConstant.EVAL_SCHEME_CHECK;
import static org.etd.compliance.engine.constant.ComplianceEngineConstant.EVAL_SUPPORT_URL_PROBE;
import static org.etd.compliance.engine.evaluator.RuleConditions.hasAnySdkCategory;
import static org.etd.compliance.engine.evaluator.RuleConditions.hasAnySdkCode;
import static org.etd.compliance.engine.evaluator.RuleConditions.hasBackgroundLocationUsage;
import static org.etd.compliance.engine.evaluator.RuleConditions.hasSdkCategory;
import static org.etd.compliance.engine.evaluator.RuleConditions.hasSdkCode;
import static org.etd.compliance.engine.evaluator.RuleConditions.hasVerticalCategory;
import static org.etd.compliance.engine.evaluator.RuleConditions.insecurePolicyUrl;
import static org.etd.compliance.engine.evaluator.RuleConditions.isBlank;
import static org.etd.compliance.engine.evaluator.RuleConditions.readBooleanFlag;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Optional;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.constant.EvidenceCode;
import org.etd.compliance.engine.constant.RuleConditionField;
import org.etd.compliance.engine.controller.vo.AppAdsTxtProbeVO;
import org.etd.compliance.engine.controller.vo.DetectedSdkVO;
import org.etd.compliance.engine.controller.vo.StoreApiProbeVO;
import org.etd.compliance.engine.core.CheckReason;
import org.etd.compliance.engine.model.RuleDefinitionModel;
import org.etd.compliance.engine.model.ScanFacts;

/** 统一检查平台、市场、业务触发条件和必要输入。内部检查只返回阻止执行的原因。 */
public final class RulePrerequisites {

    private RulePrerequisites() {
    }

    /** 从此目标版本开始检查通知权限。 */
    private static final int PUSH_PERMISSION_SDK = 33;
    /** 条件中必须先取得问卷回答的字段名。 */
    private static final List<String> FLAG_KEYS = List.of(
            "forbiddenTrueFlag", "requireQuestionnaireTrue", "requireFlagFalse", "unlessFlagTrue");

    /**
     * 返回当前已能确定的原因。空表示可以进入领域判断，绝不能据此判为通过。
     * @param context 本条规则和本次扫描的只读输入
     * @return 无需调用评估器即可确定的原因
     */
    public static Optional<CheckReason> check(RuleContext context) {
        return checkRule(context.rule(), context.facts(), context.sdks(), context.probe(), context.store());
    }

    private static Optional<CheckReason> checkRule(RuleDefinitionModel rule, ScanFacts request,
            List<DetectedSdkVO> sdks, AppAdsTxtProbeVO probe, StoreApiProbeVO store) {
        String platform = rule.getPlatform().trim();
        if (!ComplianceEngineConstant.PLATFORM_BOTH.equalsIgnoreCase(platform)
                && !platform.equalsIgnoreCase(request.getPlatform().trim())) {
            return Optional.of(CheckReason.PLATFORM);
        }
        if (!matchesTargetMarket(rule.getTargetMarkets(), request.getTargetMarkets())) {
            List<String> markets = request.getTargetMarkets();
            return markets == null || markets.isEmpty() ? Optional.of(CheckReason.MARKETS) : Optional.of(CheckReason.REGION);
        }
        String type = rule.getEvaluatorType();
        JsonNode condition = rule.getCondition();
        if (isBlank(type) || condition == null || !condition.isObject()) {
            return Optional.of(CheckReason.EXECUTION);
        }
        Optional<CheckReason> scope = checkScope(condition, request, sdks);
        if (scope.isPresent()) {
            return scope;
        }
        if (ComplianceEngineConstant.EVAL_STORE_API_PROBE_CHECK.equals(type)) {
            return checkStore(condition, store);
        }
        if (ComplianceEngineConstant.EVAL_MIN_TARGET_SDK.equals(type)) {
            return request.getTargetSdkVersion() == null ? Optional.of(CheckReason.TARGET) : Optional.empty();
        }
        Optional<CheckReason> applicability = checkScenario(type, condition, request, sdks);
        return applicability.isPresent() ? applicability : checkInput(type, condition, request, probe);
    }

    private static Optional<CheckReason> checkScenario(String type, JsonNode cond, ScanFacts request, List<DetectedSdkVO> sdks) {
        if (cond.has("onlyForGoodsType") && !cond.path("onlyForGoodsType").asText().equalsIgnoreCase(request.getBusinessGoodsType())) {
            return isBlank(request.getBusinessGoodsType()) ? Optional.of(CheckReason.QUESTION) : Optional.of(CheckReason.SCENARIO);
        }
        if (ComplianceEngineConstant.EVAL_REGIONAL_EXTERNAL_PAYMENT.equals(type)
                && !ComplianceEngineConstant.GOODS_DIGITAL.equalsIgnoreCase(request.getBusinessGoodsType())) {
            return isBlank(request.getBusinessGoodsType()) ? Optional.of(CheckReason.QUESTION) : Optional.of(CheckReason.SCENARIO);
        }
        if ((ComplianceEngineConstant.EVAL_REGIONAL_EXTERNAL_PAYMENT.equals(type)
                || ComplianceEngineConstant.EVAL_PCI_DSS_TRANSPORT.equals(type))
                && !hasSdkCategory(sdks, ComplianceEngineConstant.CATEGORY_THIRD_PARTY_PAYMENT)) {
            return missingSdk(request);
        }
        if (ComplianceEngineConstant.EVAL_PRIVACY_SANDBOX_ADATTRIBUTION.equals(type)
                && !hasSdkCategory(sdks, ComplianceEngineConstant.CATEGORY_AD_NETWORK)) {
            return missingSdk(request);
        }
        if (ComplianceEngineConstant.EVAL_MISSING_MANIFEST_KEY.equals(type)) {
            return checkManifest(cond, request, sdks);
        }
        if (ComplianceEngineConstant.EVAL_PUSH_NOTIFICATION_PERM.equals(type)
                && request.getTargetSdkVersion() != null && request.getTargetSdkVersion() < PUSH_PERMISSION_SDK) {
            return Optional.of(CheckReason.SCENARIO);
        }
        return Optional.empty();
    }

    /** 单一锁文件没有命中指定 SDK 时，保留整包证据缺口。 */
    private static Optional<CheckReason> missingSdk(ScanFacts request) {
        if (request.getRawDependencies() == null || request.getEvidence().hasScopedDependencies()) {
            return Optional.of(CheckReason.DEPENDENCIES);
        }
        return Optional.of(CheckReason.SCENARIO);
    }

    private static Optional<CheckReason> checkScope(JsonNode cond, ScanFacts request, List<DetectedSdkVO> sdks) {
        if (cond.has("whenQuestionnaireTrue")) {
            Boolean enabled = readBooleanFlag(request, cond.path("whenQuestionnaireTrue").asText());
            if (!Boolean.TRUE.equals(enabled)) {
                return enabled == null ? Optional.of(CheckReason.QUESTION) : Optional.of(CheckReason.SCENARIO);
            }
        }
        if (cond.has("whenVerticalCategory") && !hasVerticalCategory(request, cond.path("whenVerticalCategory").asText())) {
            return request.getVerticalCategories() == null ? Optional.of(CheckReason.QUESTION) : Optional.of(CheckReason.SCENARIO);
        }
        if (cond.has("whenHasBackgroundLocation") && !hasBackgroundLocationUsage(request)) {
            boolean android = ComplianceEngineConstant.PLATFORM_ANDROID.equalsIgnoreCase(request.getPlatform());
            return (android ? request.getPermissions() : request.getBackgroundModes()) == null
                    ? Optional.of(CheckReason.INPUT) : Optional.of(CheckReason.SCENARIO);
        }
        if (outsideSdkScope(cond, sdks)) {
            return missingSdk(request);
        }
        if (cond.has("businessGoodsType") && !cond.path("businessGoodsType").asText().equalsIgnoreCase(request.getBusinessGoodsType())) {
            return isBlank(request.getBusinessGoodsType()) ? Optional.of(CheckReason.QUESTION) : Optional.of(CheckReason.SCENARIO);
        }
        return checkQuestionnaireScope(cond, request);
    }

    /** 优先确认适用范围，例外成立时无需再填写被豁免的问题。 */
    private static Optional<CheckReason> checkQuestionnaireScope(JsonNode cond, ScanFacts request) {
        String iosTrigger = RuleConditionField.WHEN_IOS_FLAG_TRUE.getCode();
        if (ComplianceEngineConstant.PLATFORM_IOS.equals(request.getPlatform()) && cond.has(iosTrigger)) {
            Boolean web = readBooleanFlag(request, cond.path(iosTrigger).asText());
            if (!Boolean.TRUE.equals(web)) {
                return Optional.of(web == null ? CheckReason.QUESTION : CheckReason.SCENARIO);
            }
        }
        String exception = RuleConditionField.UNLESS_FLAG_TRUE.getCode();
        if (cond.has(RuleConditionField.REQUIRE_QUESTIONNAIRE_TRUE.getCode()) && cond.has(exception)
                && Boolean.TRUE.equals(readBooleanFlag(request, cond.path(exception).asText()))) {
            return Optional.of(CheckReason.SCENARIO);
        }
        return checkFlags(cond, request);
    }

    private static boolean outsideSdkScope(JsonNode cond, List<DetectedSdkVO> sdks) {
        return cond.has("whenHasSdkCategory") && !hasSdkCategory(sdks, cond.path("whenHasSdkCategory").asText())
                || cond.has("whenHasAnySdkCategory") && !hasAnySdkCategory(sdks, cond.path("whenHasAnySdkCategory"))
                || cond.has("hasSdkCategory") && !hasSdkCategory(sdks, cond.path("hasSdkCategory").asText())
                || cond.has("hasSdkCode") && !hasSdkCode(sdks, cond.path("hasSdkCode").asText())
                || cond.has("hasAnySdk") && !hasAnySdkCode(sdks, cond.path("hasAnySdk"));
    }

    private static Optional<CheckReason> checkFlags(JsonNode cond, ScanFacts request) {
        for (String key : FLAG_KEYS) {
            if (cond.has(key) && readBooleanFlag(request, cond.path(key).asText()) == null) {
                return Optional.of(CheckReason.QUESTION);
            }
        }
        if (cond.has("forbiddenTrueConfigKey") && request.getFacebookAutoLogAppEventsEnabled() == null
                || cond.has("forbiddenAdMobAppIdPrefix") && isBlank(request.getAdMobAppId())) {
            return Optional.of(CheckReason.INPUT);
        }
        if ((cond.has("unlessHasEntitlements") || cond.has("unlessHasEntitlement")) && request.getEntitlements() == null) {
            return Optional.of(CheckReason.INPUT);
        }
        return Optional.empty();
    }

    private static Optional<CheckReason> checkStore(JsonNode condition, StoreApiProbeVO store) {
        String check = condition.path("checkType").asText();
        boolean apple = ComplianceEngineConstant.CHECK_APPLE_IAP.equals(check);
        String provider = apple ? ComplianceEngineConstant.STORE_API_APPLE_ASC : ComplianceEngineConstant.STORE_API_GOOGLE_PLAY;
        if (store == null || !provider.equals(store.getProvider())) {
            return Optional.of(CheckReason.STORE);
        }
        if (!store.isConnected() || !apple && store.getVitalsWindowEnd() == null) {
            return Optional.of(isBlank(store.getErrorMessage()) ? CheckReason.STORE : CheckReason.PROBE);
        }
        return Optional.empty();
    }

    private static Optional<CheckReason> checkInput(String type, JsonNode cond, ScanFacts r, AppAdsTxtProbeVO probe) {
        return switch (type) {
            case EVAL_MIN_IOS_SDK -> checkVersion(r.getIosBuildSdkVersion());
            case EVAL_MIN_IOS_OS_VERSION -> checkVersion(r.getIosMinimumOsVersion());
            case EVAL_AAB_BASE_SIZE_LIMIT -> missing(r.getBaseModuleDownloadBytes() == null || r.getBaseModuleDownloadBytes() <= 0);
            case EVAL_MISSING_ENTITLEMENT -> missing(r.getEntitlements() == null);
            case EVAL_REQUIRED_REASON_API_CHECK -> missing(!Boolean.TRUE.equals(r.getHasPrivacyManifest())
                    || r.getDeclaredRequiredReasonApis() == null);
            case EVAL_MISSING_SKADNETWORK -> missing(r.getManifestKeys() == null || r.getSkadnetworkIds() == null);
            case EVAL_PLIST_DESCRIPTION_QUALITY -> missing(r.getManifestKeys() == null);
            case EVAL_IOS_LOCAL_NETWORK -> missing(r.getBonjourServices() == null || r.getManifestKeys() == null);
            case EVAL_SCHEME_CHECK -> missing("backgroundModes".equals(cond.path("checkField").asText())
                    ? r.getBackgroundModes() == null : r.getQuerySchemes() == null);
            case EVAL_METADATA_PROMOTIONAL_CHECK -> missing(isBlank(r.getStoreTitle()) && isBlank(r.getAppDisplayName()));
            case EVAL_AD_COPY_POLICY_CHECK -> missing(isBlank(r.getAdCopyText()));
            default -> checkPlatformInput(type, cond, r, probe);
        };
    }

    private static Optional<CheckReason> checkPlatformInput(String type, JsonNode cond, ScanFacts r, AppAdsTxtProbeVO probe) {
        boolean android = ComplianceEngineConstant.PLATFORM_ANDROID.equalsIgnoreCase(r.getPlatform());
        return switch (type) {
            case EVAL_AD_ID_POLICY_CHECK -> missing(r.getPermissions() == null || r.getTargetsChildrenUnder13() == null);
            case EVAL_PUSH_NOTIFICATION_PERM -> missing(r.getPermissions() == null || r.getTargetSdkVersion() == null);
            case EVAL_PROMINENT_DISCLOSURE -> missing(r.getPermissions() == null || r.getHasProminentDisclosure() == null);
            case EVAL_ANDROID_FGS_MATCH -> missing(r.getPermissions() == null || r.getForegroundServiceTypes() == null
                    && !Boolean.TRUE.equals(r.getHasServiceMissingFgsType()));
            case EVAL_NATIVE_LIB_CHECK -> checkNative(r, cond);
            case EVAL_FAMILIES_ADS_WHITELIST -> checkFamilies(r);
            case EVAL_PRIVACY_SANDBOX_ADATTRIBUTION -> missing((android ? r.getPermissions() : r.getManifestKeys()) == null);
            case EVAL_REGIONAL_EXTERNAL_PAYMENT -> missing(isBlank(r.getBusinessGoodsType()) || r.getTargetMarkets() == null
                    || (android ? r.getHasGoogleExternalBillingDeclared() : r.getEntitlements()) == null);
            default -> checkProbe(type, r, probe);
        };
    }

    private static Optional<CheckReason> checkFamilies(ScanFacts request) {
        if (Boolean.FALSE.equals(request.getTargetsChildrenUnder13())) {
            return Optional.of(CheckReason.SCENARIO);
        }
        return missing(request.getTargetsChildrenUnder13() == null || request.getRawDependencies() == null);
    }

    private static Optional<CheckReason> checkNative(ScanFacts request, JsonNode cond) {
        if (cond.path(RuleConditionField.SKIP_WHEN_BINARY_MODE.getCode()).asBoolean()
                && ComplianceEngineConstant.INPUT_MODE_BINARY.equals(request.getInputMode())
                && request.getEvidence().hasCompleteBinary(EvidenceCode.UNALIGNED16_KB_SO_LIBS)) {
            return Optional.of(CheckReason.SCENARIO);
        }
        if (Boolean.FALSE.equals(request.getHasNativeSoLibs())) {
            return Optional.of(CheckReason.SCENARIO);
        }
        if (request.getNativeAbis() != null && request.getNativeAbis().isEmpty()
                && !Boolean.TRUE.equals(request.getHasNativeSoLibs())) {
            return Optional.of(CheckReason.SCENARIO);
        }
        return missing(request.getNativeAbis() == null);
    }

    private static Optional<CheckReason> checkManifest(JsonNode condition, ScanFacts request, List<DetectedSdkVO> sdks) {
        if (condition.has("checkField")) {
            return missing(request.getHasPrivacyManifest() == null);
        }
        if (condition.has("requiredPlistKeys")) {
            return missing(request.getManifestKeys() == null);
        }
        if (request.getRawDependencies() == null) {
            return Optional.of(CheckReason.DEPENDENCIES);
        }
        boolean needsCmp = hasAnySdkCode(sdks, condition.path("requireCmpForSdks"))
                || hasAnySdkCategory(sdks, condition.path("requireCmpForCategories"));
        boolean needsV2 = hasAnySdkCode(sdks, condition.path("requireConsentModeV2ForSdks"));
        if (!needsCmp && !needsV2) {
            return missingSdk(request);
        }
        String category = condition.path("requireAnySdkCategory").asText(ComplianceEngineConstant.CATEGORY_CMP);
        if (needsCmp && !hasSdkCategory(sdks, category)) {
            return request.getEvidence().hasScopedDependencies() ? Optional.of(CheckReason.DEPENDENCIES) : Optional.empty();
        }
        return missing(needsV2 && request.getHasConsentModeV2Keys() == null);
    }

    private static Optional<CheckReason> checkVersion(String version) {
        if (isBlank(version)) {
            return Optional.of(CheckReason.INPUT);
        }
        return version.matches("[0-9]+(?:\\.[0-9]+)*(?:[-+].+)?") ? Optional.empty() : Optional.of(CheckReason.PARSE);
    }

    private static Optional<CheckReason> missing(boolean incomplete) {
        return incomplete ? Optional.of(CheckReason.INPUT) : Optional.empty();
    }

    private static Optional<CheckReason> checkProbe(String type, ScanFacts r, AppAdsTxtProbeVO p) {
        boolean skipped = Boolean.TRUE.equals(r.getSkipDomainProbe()) || p == null;
        return switch (type) {
            case EVAL_PRIVACY_POLICY_PROBE -> checkPolicy(r, p, skipped);
            case EVAL_PRIVACY_POLICY_SDK_CONSISTENCY, EVAL_PRIVACY_ENTITY_CONSISTENCY ->
                    checkPolicyText(type, r, p, skipped);
            case EVAL_AD_LANDING_PAGE_PROBE -> skipped || isBlank(r.getAdLandingPageUrl()) ? Optional.of(CheckReason.URL)
                    : probeOutcome(p.getAdLandingPageHttpStatus(), p.isAdLandingPageReachable(), p.getAdLandingPageError());
            case EVAL_SUPPORT_URL_PROBE -> skipped || isBlank(r.getSupportUrl()) ? Optional.of(CheckReason.URL)
                    : probeOutcome(p.getSupportUrlHttpStatus(), p.isSupportUrlReachable(), p.getSupportUrlError());
            case EVAL_DEEP_LINK_PROBE -> skipped || !Boolean.TRUE.equals(r.getCheckDeepLinks())
                    || isBlank(r.getDeveloperDomain()) ? Optional.of(CheckReason.URL)
                    : probeOutcome(p.getDeepLinkHttpStatus(), p.isDeepLinkReachable(), p.getDeepLinkError());
            case EVAL_APP_ADS_TXT_CROSS_CHECK -> skipped || isBlank(r.getDeveloperDomain()) ? Optional.of(CheckReason.URL)
                    : probeOutcome(p.getAppAdsTxtHttpStatus(), p.isAppAdsTxtReachable(), p.getErrorMessage());
            default -> Optional.empty();
        };
    }

    private static Optional<CheckReason> checkPolicy(ScanFacts r, AppAdsTxtProbeVO probe, boolean skipped) {
        if (isBlank(r.getPrivacyPolicyUrl())) {
            return Optional.of(CheckReason.URL);
        }
        if (insecurePolicyUrl(r)) {
            // 地址本身已证明不满足 HTTPS 要求，由评估器生成具体原因。
            return Optional.empty();
        }
        if (skipped) {
            return Optional.of(CheckReason.URL);
        }
        return probeOutcome(probe.getPrivacyPolicyHttpStatus(), probe.isPrivacyPolicyReachable(), probe.getPrivacyPolicyError());
    }

    private static Optional<CheckReason> checkPolicyText(String type, ScanFacts r, AppAdsTxtProbeVO p, boolean skipped) {
        if (skipped) {
            return Optional.of(CheckReason.URL);
        }
        Optional<CheckReason> result = probeOutcome(p.getPrivacyPolicyHttpStatus(), p.isPrivacyPolicyReachable(), p.getPrivacyPolicyError());
        if (result.isPresent()) {
            return result;
        }
        if (!p.isPrivacyPolicyReachable() || !p.isPrivacyPolicyTextAvailable()) {
            return Optional.of(CheckReason.URL);
        }
        if (ComplianceEngineConstant.EVAL_PRIVACY_ENTITY_CONSISTENCY.equals(type)) {
            return missing(isBlank(r.getDeveloperEntityName()) && isBlank(r.getDeveloperContactEmail()));
        }
        return missing(r.getRawDependencies() == null);
    }

    private static Optional<CheckReason> probeOutcome(int httpStatus, boolean reachable, String error) {
        if (httpStatus <= 0 && !reachable) {
            return isBlank(error) ? Optional.of(CheckReason.URL) : Optional.of(CheckReason.PROBE);
        }
        if (httpStatus >= 500 || httpStatus == 429 || httpStatus == 408) {
            return Optional.of(CheckReason.PROBE);
        }
        return Optional.empty();
    }

    private static boolean matchesTargetMarket(List<String> ruleMarkets, List<String> userMarkets) {
        if (ruleMarkets == null || ruleMarkets.isEmpty()) {
            return true;
        }
        for (String rm : ruleMarkets) {
            if (ComplianceEngineConstant.MARKET_GLOBAL.equalsIgnoreCase(rm)) {
                return true;
            }
        }
        if (userMarkets == null || userMarkets.isEmpty()) {
            return false;
        }
        for (String um : userMarkets) {
            for (String rm : ruleMarkets) {
                if (rm.equalsIgnoreCase(um)) {
                    return true;
                }
            }
        }
        return false;
    }
}
