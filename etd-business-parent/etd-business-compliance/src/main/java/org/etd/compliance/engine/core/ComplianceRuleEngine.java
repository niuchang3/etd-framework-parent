package org.etd.compliance.engine.core;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import lombok.Getter;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.controller.dto.ScanRequestDTO;
import org.etd.compliance.engine.controller.vo.AppAdsTxtProbeVO;
import org.etd.compliance.engine.controller.vo.ComplianceFindingVO;
import org.etd.compliance.engine.controller.vo.DetectedSdkVO;
import org.etd.compliance.engine.model.RuleDefinitionModel;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.model.RuleI18nModel;
import org.etd.compliance.engine.model.SdkCatalogModel;
import org.springframework.stereotype.Component;

/** 4 大支柱确定性合规规则评估引擎：逐条输出失败项与通过项，均附带官方条款原文出处。 */
@Component
public class ComplianceRuleEngine {

    /** 执行全部适用规则，返回命中风险列表与已通过检查项明细列表。 */
    public EvaluationResult evaluate(
            ScanRequestDTO request,
            List<DetectedSdkVO> detectedSdks,
            AppAdsTxtProbeVO probeResult,
            RuleEngineSnapshot snapshot,
            String locale) {
        List<ComplianceFindingVO> findings = new ArrayList<ComplianceFindingVO>();
        List<ComplianceFindingVO> passedChecks = new ArrayList<ComplianceFindingVO>();

        for (RuleDefinitionModel rule : snapshot.getRules()) {
            if (!isApplicable(rule, request)) {
                continue;
            }
            Map<String, String> params = evaluateRule(rule, request, detectedSdks, probeResult, snapshot);
            if (params == null) {
                passedChecks.add(renderItem(rule, Collections.emptyMap(),
                        ComplianceEngineConstant.CHECK_STATUS_PASSED, snapshot, locale));
                continue;
            }
            findings.add(renderItem(rule, params,
                    ComplianceEngineConstant.CHECK_STATUS_FAILED, snapshot, locale));
        }
        return new EvaluationResult(findings, passedChecks);
    }

    private boolean isApplicable(RuleDefinitionModel rule, ScanRequestDTO request) {
        String reqPlatform = request.getPlatform().trim().toLowerCase(Locale.ROOT);
        String rulePlatform = rule.getPlatform().trim().toLowerCase(Locale.ROOT);
        if (!ComplianceEngineConstant.PLATFORM_BOTH.equals(rulePlatform) && !rulePlatform.equals(reqPlatform)) {
            return false;
        }
        return matchesTargetMarket(rule.getTargetMarkets(), request.getTargetMarkets());
    }

    private boolean matchesTargetMarket(List<String> ruleMarkets, List<String> userMarkets) {
        if (ruleMarkets == null || ruleMarkets.isEmpty()) {
            return true;
        }
        for (String rm : ruleMarkets) {
            if (ComplianceEngineConstant.MARKET_GLOBAL.equalsIgnoreCase(rm)) {
                return true;
            }
        }
        if (userMarkets == null || userMarkets.isEmpty()) {
            return true;
        }
        for (String um : userMarkets) {
            if (ComplianceEngineConstant.MARKET_GLOBAL.equalsIgnoreCase(um)) {
                return true;
            }
            for (String rm : ruleMarkets) {
                if (rm.equalsIgnoreCase(um)) {
                    return true;
                }
            }
        }
        return false;
    }

    private Map<String, String> evaluateRule(
            RuleDefinitionModel rule,
            ScanRequestDTO request,
            List<DetectedSdkVO> detectedSdks,
            AppAdsTxtProbeVO probeResult,
            RuleEngineSnapshot snapshot) {
        String type = rule.getEvaluatorType();
        JsonNode cond = rule.getCondition();
        if (ComplianceEngineConstant.EVAL_MIN_TARGET_SDK.equals(type)) {
            return evalMinTargetSdk(cond, request);
        }
        if (ComplianceEngineConstant.EVAL_MIN_SDK_VERSION.equals(type)) {
            return evalMinSdkVersion(detectedSdks);
        }
        if (ComplianceEngineConstant.EVAL_MISSING_MANIFEST_KEY.equals(type)) {
            return evalMissingManifestKey(cond, request, detectedSdks);
        }
        if (ComplianceEngineConstant.EVAL_MISSING_ENTITLEMENT.equals(type)) {
            return evalMissingEntitlement(cond, request, detectedSdks);
        }
        if (ComplianceEngineConstant.EVAL_SDK_CONFLICT.equals(type)) {
            return evalSdkConflict(cond, request, detectedSdks);
        }
        if (ComplianceEngineConstant.EVAL_BOOLEAN_CONFIG_CONFLICT.equals(type)) {
            return evalBooleanConfigConflict(cond, request, detectedSdks);
        }
        if (ComplianceEngineConstant.EVAL_APP_ADS_TXT_CROSS_CHECK.equals(type)) {
            return evalAppAdsTxtCrossCheck(request, detectedSdks, probeResult);
        }
        if (ComplianceEngineConstant.EVAL_MISSING_SKADNETWORK.equals(type)) {
            return evalMissingSkAdNetwork(cond, request, detectedSdks);
        }
        if (ComplianceEngineConstant.EVAL_FORBIDDEN_PERMISSION.equals(type)) {
            return evalForbiddenPermission(cond, request);
        }
        if (ComplianceEngineConstant.EVAL_NATIVE_LIB_CHECK.equals(type)) {
            return evalNativeLibCheck(cond, request);
        }
        if (ComplianceEngineConstant.EVAL_AD_ID_POLICY_CHECK.equals(type)) {
            return evalAdIdPolicyCheck(cond, request, detectedSdks);
        }
        if (ComplianceEngineConstant.EVAL_PLIST_DESCRIPTION_QUALITY.equals(type)) {
            return evalPlistDescriptionQuality(cond, request);
        }
        if (ComplianceEngineConstant.EVAL_SCHEME_CHECK.equals(type)) {
            return evalSchemeCheck(cond, request);
        }
        if (ComplianceEngineConstant.EVAL_MIN_IOS_SDK.equals(type)) {
            return evalMinIosSdk(cond, request);
        }
        if (ComplianceEngineConstant.EVAL_REQUIRED_REASON_API_CHECK.equals(type)) {
            return evalRequiredReasonApiCheck(request, detectedSdks, snapshot);
        }
        if (ComplianceEngineConstant.EVAL_PRIVACY_POLICY_PROBE.equals(type)) {
            return evalPrivacyPolicyProbe(request, probeResult);
        }
        return null;
    }

    private Map<String, String> evalMinIosSdk(JsonNode cond, ScanRequestDTO request) {
        String currentVersion = request.getIosBuildSdkVersion();
        if (currentVersion == null || currentVersion.isBlank()) {
            return null;
        }
        String minIosSdk = cond.path("minIosSdk").asText("18.0");
        if (compareMajorMinor(currentVersion, minIosSdk) >= 0) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("currentIosSdk", currentVersion.trim());
        params.put("minIosSdk", minIosSdk);
        return params;
    }

    private int compareMajorMinor(String current, String required) {
        int[] cur = parseMajorMinor(current);
        int[] req = parseMajorMinor(required);
        if (cur[0] != req[0]) {
            return Integer.compare(cur[0], req[0]);
        }
        return Integer.compare(cur[1], req[1]);
    }

    private int[] parseMajorMinor(String version) {
        String digits = version.replaceAll("[^0-9.]", "");
        if (digits.isEmpty()) {
            return new int[] { 0, 0 };
        }
        String[] parts = digits.split("\\.");
        int major = parts.length > 0 && !parts[0].isEmpty() ? Integer.parseInt(parts[0]) : 0;
        int minor = parts.length > 1 && !parts[1].isEmpty() ? Integer.parseInt(parts[1]) : 0;
        return new int[] { major, minor };
    }

    private Map<String, String> evalRequiredReasonApiCheck(
            ScanRequestDTO request, List<DetectedSdkVO> detectedSdks, RuleEngineSnapshot snapshot) {
        if (!Boolean.TRUE.equals(request.getHasPrivacyManifest()) || detectedSdks.isEmpty()) {
            return null;
        }
        Set<String> required = collectRequiredReasonApiCategories(detectedSdks, snapshot);
        if (required.isEmpty()) {
            return null;
        }
        Set<String> declared = normalizeDeclaredApis(request.getDeclaredRequiredReasonApis());
        List<String> missing = new ArrayList<String>();
        for (String category : required) {
            if (!declared.contains(category.toLowerCase(Locale.ROOT))) {
                missing.add(category);
            }
        }
        if (missing.isEmpty()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("missingCategories", String.join(", ", missing));
        return params;
    }

    private Set<String> collectRequiredReasonApiCategories(
            List<DetectedSdkVO> detectedSdks, RuleEngineSnapshot snapshot) {
        Set<String> categories = new LinkedHashSet<String>();
        for (DetectedSdkVO sdkVo : detectedSdks) {
            SdkCatalogModel model = snapshot.getSdkByCode().get(sdkVo.getSdkCode());
            if (model == null || model.getApplePrivacyManifest() == null) {
                continue;
            }
            JsonNode apis = model.getApplePrivacyManifest().path("requiredReasonApis");
            if (!apis.isArray()) {
                continue;
            }
            for (JsonNode api : apis) {
                String cat = api.path("category").asText();
                if (!cat.isBlank()) {
                    categories.add(cat);
                }
            }
        }
        return categories;
    }

    private Set<String> normalizeDeclaredApis(List<String> declaredApis) {
        Set<String> set = new LinkedHashSet<String>();
        if (declaredApis == null) {
            return set;
        }
        for (String api : declaredApis) {
            if (api != null && !api.isBlank()) {
                set.add(api.trim().toLowerCase(Locale.ROOT));
            }
        }
        return set;
    }

    private Map<String, String> evalPrivacyPolicyProbe(ScanRequestDTO request, AppAdsTxtProbeVO probeResult) {
        String url = request.getPrivacyPolicyUrl();
        if (url == null || url.isBlank()) {
            return null;
        }
        String trimmed = url.trim();
        if (!trimmed.toLowerCase(Locale.ROOT).startsWith("https://")) {
            Map<String, String> params = new HashMap<String, String>();
            params.put("privacyPolicyUrl", trimmed);
            params.put("reason", "must use HTTPS");
            return params;
        }
        if (probeResult == null || probeResult.isPrivacyPolicyReachable()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("privacyPolicyUrl", trimmed);
        String reason = probeResult.getPrivacyPolicyError();
        params.put("reason", reason == null || reason.isBlank() ? "unreachable" : reason);
        return params;
    }

    private Map<String, String> evalMinTargetSdk(JsonNode cond, ScanRequestDTO request) {
        int minSdk = cond.path("minTargetSdk").asInt(35);
        Integer currentSdk = request.getTargetSdkVersion();
        if (currentSdk == null || currentSdk >= minSdk) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("currentSdk", String.valueOf(currentSdk));
        params.put("minTargetSdk", String.valueOf(minSdk));
        return params;
    }

    private Map<String, String> evalMinSdkVersion(List<DetectedSdkVO> detectedSdks) {
        List<String> outdated = new ArrayList<String>();
        for (DetectedSdkVO sdk : detectedSdks) {
            if (Boolean.FALSE.equals(sdk.getVersionCompliant())) {
                outdated.add(sdk.getSdkName() + " (" + sdk.getDetectedVersion()
                        + " < " + sdk.getMinCompliantVersion() + ")");
            }
        }
        if (outdated.isEmpty()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("outdatedSdks", String.join(", ", outdated));
        return params;
    }

    private Map<String, String> evalMissingManifestKey(
            JsonNode cond, ScanRequestDTO request, List<DetectedSdkVO> detectedSdks) {
        if (cond.has("checkField") && "hasPrivacyManifest".equals(cond.path("checkField").asText())) {
            return Boolean.TRUE.equals(request.getHasPrivacyManifest()) ? null : new HashMap<String, String>();
        }
        if (cond.has("requiredPlistKeys")) {
            Map<String, String> keys = request.getManifestKeys();
            for (JsonNode keyNode : cond.path("requiredPlistKeys")) {
                String key = keyNode.asText();
                if (keys == null || !keys.containsKey(key) || keys.get(key) == null || keys.get(key).isBlank()) {
                    Map<String, String> params = new HashMap<String, String>();
                    params.put("missingKey", key);
                    return params;
                }
            }
            return null;
        }
        if (cond.path("requireConsentModeV2Keys").asBoolean(false)) {
            if (!hasAnySdkCode(detectedSdks, cond.path("whenHasAnySdk"))) {
                return null;
            }
            boolean hasCmp = hasSdkCategory(detectedSdks, cond.path("requireAnySdkCategory").asText());
            boolean hasV2Keys = Boolean.TRUE.equals(request.getHasConsentModeV2Keys());
            if (!hasCmp || !hasV2Keys) {
                return new HashMap<String, String>();
            }
        }
        return null;
    }

    private Map<String, String> evalMissingEntitlement(
            JsonNode cond, ScanRequestDTO request, List<DetectedSdkVO> detectedSdks) {
        List<String> matchedNames = findSdkNamesByCategory(detectedSdks, cond.path("hasSdkCategory").asText());
        if (matchedNames.isEmpty() || hasEntitlement(request, cond.path("requiredEntitlement").asText())) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("detectedSdks", String.join(", ", matchedNames));
        return params;
    }

    private Map<String, String> evalSdkConflict(
            JsonNode cond, ScanRequestDTO request, List<DetectedSdkVO> detectedSdks) {
        if (cond.has("hasAnySdk") && cond.has("requireFlagFalse")) {
            if (hasAnySdkCode(detectedSdks, cond.path("hasAnySdk"))
                    && !readBooleanFlag(request, cond.path("requireFlagFalse").asText())) {
                return new HashMap<String, String>();
            }
            return null;
        }
        if (cond.has("hasSdkCode") && cond.has("whenQuestionnaireTrue")) {
            if (hasSdkCode(detectedSdks, cond.path("hasSdkCode").asText())
                    && readBooleanFlag(request, cond.path("whenQuestionnaireTrue").asText())) {
                return new HashMap<String, String>();
            }
            return null;
        }
        List<String> matchedNames = findSdkNamesByCategory(detectedSdks, cond.path("hasSdkCategory").asText());
        if (matchedNames.isEmpty()) {
            return null;
        }
        String requiredGoods = cond.path("businessGoodsType").asText();
        if (!requiredGoods.isEmpty() && !requiredGoods.equalsIgnoreCase(request.getBusinessGoodsType())) {
            return null;
        }
        String unlessEntitlement = cond.path("unlessHasEntitlement").asText();
        if (!unlessEntitlement.isEmpty() && hasEntitlement(request, unlessEntitlement)) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("detectedSdks", String.join(", ", matchedNames));
        return params;
    }

    private Map<String, String> evalBooleanConfigConflict(
            JsonNode cond, ScanRequestDTO request, List<DetectedSdkVO> detectedSdks) {
        if (cond.has("forbiddenTrueFlag")) {
            return readBooleanFlag(request, cond.path("forbiddenTrueFlag").asText())
                    ? new HashMap<String, String>() : null;
        }
        if (cond.has("whenQuestionnaireTrue") && cond.has("requireQuestionnaireTrue")) {
            boolean whenFlag = readBooleanFlag(request, cond.path("whenQuestionnaireTrue").asText());
            boolean reqFlag = readBooleanFlag(request, cond.path("requireQuestionnaireTrue").asText());
            return (whenFlag && !reqFlag) ? new HashMap<String, String>() : null;
        }
        if (cond.has("hasSdkCode") && cond.has("forbiddenTrueConfigKey")) {
            if (hasSdkCode(detectedSdks, cond.path("hasSdkCode").asText())
                    && Boolean.TRUE.equals(request.getFacebookAutoLogAppEventsEnabled())) {
                return new HashMap<String, String>();
            }
            return null;
        }
        if (cond.has("forbiddenAdMobAppIdPrefix")) {
            String prefix = cond.path("forbiddenAdMobAppIdPrefix").asText();
            if (request.getAdMobAppId() != null && request.getAdMobAppId().trim().startsWith(prefix)) {
                return new HashMap<String, String>();
            }
        }
        return null;
    }

    private Map<String, String> evalForbiddenPermission(JsonNode cond, ScanRequestDTO request) {
        List<String> declared = request.getPermissions();
        if (declared == null || declared.isEmpty()) {
            return null;
        }
        List<String> matched = new ArrayList<String>();
        for (JsonNode permNode : cond.path("permissions")) {
            String target = permNode.asText();
            for (String p : declared) {
                if (target.equalsIgnoreCase(p)) {
                    matched.add(p);
                }
            }
        }
        if (matched.isEmpty()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("matchedPermissions", String.join(", ", matched));
        return params;
    }

    private Map<String, String> evalNativeLibCheck(JsonNode cond, ScanRequestDTO request) {
        boolean hasNative = Boolean.TRUE.equals(request.getHasNativeSoLibs())
                || (request.getNativeAbis() != null && !request.getNativeAbis().isEmpty());
        if (!hasNative) {
            return null;
        }
        if (cond.path("requireArm64WhenNativeLibsPresent").asBoolean(false)) {
            boolean hasArm64 = false;
            if (request.getNativeAbis() != null) {
                for (String abi : request.getNativeAbis()) {
                    if ("arm64-v8a".equalsIgnoreCase(abi)) {
                        hasArm64 = true;
                        break;
                    }
                }
            }
            return hasArm64 ? null : new HashMap<String, String>();
        }
        if (cond.path("warn16KbAlignmentWhenNativeLibsPresent").asBoolean(false)) {
            return new HashMap<String, String>();
        }
        return null;
    }

    private Map<String, String> evalAdIdPolicyCheck(
            JsonNode cond, ScanRequestDTO request, List<DetectedSdkVO> detectedSdks) {
        String adIdPerm = cond.path("adIdPermission").asText();
        boolean hasAdIdPerm = hasPermission(request, adIdPerm);
        if (Boolean.TRUE.equals(request.getTargetsChildrenUnder13()) && hasAdIdPerm) {
            return new HashMap<String, String>();
        }
        boolean hasAdNetwork = hasSdkCategory(detectedSdks, ComplianceEngineConstant.CATEGORY_AD_NETWORK);
        Integer targetSdk = request.getTargetSdkVersion();
        if (hasAdNetwork && !Boolean.TRUE.equals(request.getTargetsChildrenUnder13())
                && targetSdk != null && targetSdk >= 33 && !hasAdIdPerm) {
            return new HashMap<String, String>();
        }
        return null;
    }

    private Map<String, String> evalPlistDescriptionQuality(JsonNode cond, ScanRequestDTO request) {
        Map<String, String> keys = request.getManifestKeys();
        if (keys == null || keys.isEmpty()) {
            return null;
        }
        int minLen = cond.path("minLength").asInt(15);
        List<String> weakKeys = new ArrayList<String>();
        for (Map.Entry<String, String> entry : keys.entrySet()) {
            String key = entry.getKey();
            if (!key.startsWith("NS") || !key.endsWith("UsageDescription")) {
                continue;
            }
            String val = entry.getValue() == null ? "" : entry.getValue().trim();
            if ("detected".equalsIgnoreCase(val)) {
                continue;
            }
            if (val.length() < minLen || containsForbiddenWord(val, cond.path("forbiddenWords"))) {
                weakKeys.add(key);
            }
        }
        if (weakKeys.isEmpty()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("weakKeys", String.join(", ", weakKeys));
        return params;
    }

    private boolean containsForbiddenWord(String text, JsonNode words) {
        String lower = text.toLowerCase(Locale.ROOT);
        if (words != null && words.isArray()) {
            for (JsonNode w : words) {
                if (lower.contains(w.asText().toLowerCase(Locale.ROOT))) {
                    return true;
                }
            }
        }
        return false;
    }

    private Map<String, String> evalSchemeCheck(JsonNode cond, ScanRequestDTO request) {
        String onlyGoods = cond.path("onlyForGoodsType").asText();
        if (!onlyGoods.isEmpty() && !onlyGoods.equalsIgnoreCase(request.getBusinessGoodsType())) {
            return null;
        }
        String field = cond.path("checkField").asText();
        List<String> source = "backgroundModes".equals(field) ? request.getBackgroundModes() : request.getQuerySchemes();
        if (source == null || source.isEmpty()) {
            return null;
        }
        List<String> matched = new ArrayList<String>();
        for (JsonNode watched : cond.path("watchedValues")) {
            String target = watched.asText();
            for (String val : source) {
                if (target.equalsIgnoreCase(val) && !matched.contains(val)) {
                    matched.add(val);
                }
            }
        }
        if (matched.isEmpty()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("matchedValues", String.join(", ", matched));
        return params;
    }

    private Map<String, String> evalAppAdsTxtCrossCheck(
            ScanRequestDTO request, List<DetectedSdkVO> detectedSdks, AppAdsTxtProbeVO probeResult) {
        List<String> requiredDomains = collectRequiredAdDomains(detectedSdks);
        if (requiredDomains.isEmpty()) {
            return null;
        }
        if (probeResult == null) {
            if (request.getDeveloperDomain() == null || request.getDeveloperDomain().isBlank()) {
                Map<String, String> params = new HashMap<String, String>();
                params.put("domain", "yourdomain.com");
                params.put("missingDomains", String.join(", ", requiredDomains));
                return params;
            }
            return null;
        }
        boolean hasMissing = !probeResult.isAppAdsTxtReachable()
                || !probeResult.getMissingAdDomains().isEmpty()
                || probeResult.isRobotsTxtBlockingAppAds();
        if (!hasMissing) {
            return null;
        }
        List<String> missing = probeResult.getMissingAdDomains().isEmpty()
                ? requiredDomains : probeResult.getMissingAdDomains();
        Map<String, String> params = new HashMap<String, String>();
        params.put("domain", probeResult.getDomain() == null ? "yourdomain.com" : probeResult.getDomain());
        params.put("missingDomains", String.join(", ", missing));
        return params;
    }

    private Map<String, String> evalMissingSkAdNetwork(
            JsonNode cond, ScanRequestDTO request, List<DetectedSdkVO> detectedSdks) {
        if (!hasSdkCategory(detectedSdks, cond.path("hasSdkCategory").asText())) {
            return null;
        }
        String attKey = cond.path("requirePlistKey").asText();
        Map<String, String> keys = request.getManifestKeys();
        boolean missingAtt = !attKey.isEmpty()
                && (keys == null || !keys.containsKey(attKey) || keys.get(attKey) == null || keys.get(attKey).isBlank());
        if (missingAtt || hasMissingSkAdNetworks(request, detectedSdks)) {
            return new HashMap<String, String>();
        }
        return null;
    }

    private boolean hasMissingSkAdNetworks(ScanRequestDTO request, List<DetectedSdkVO> detectedSdks) {
        Set<String> present = new LinkedHashSet<String>();
        if (request.getSkadnetworkIds() != null) {
            for (String id : request.getSkadnetworkIds()) {
                if (id != null) {
                    present.add(id.trim().toLowerCase(Locale.ROOT));
                }
            }
        }
        for (DetectedSdkVO sdk : detectedSdks) {
            if (sdk.getSkadnetworkIds() == null) {
                continue;
            }
            for (String required : sdk.getSkadnetworkIds()) {
                if (!present.contains(required.toLowerCase(Locale.ROOT))) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean readBooleanFlag(ScanRequestDTO request, String fieldName) {
        if ("supportsAccountCreation".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getSupportsAccountCreation());
        }
        if ("hasAccountDeletionFlow".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasAccountDeletionFlow());
        }
        if ("hasMonetization".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasMonetization());
        }
        if ("hasDsaTraderVerified".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasDsaTraderVerified());
        }
        if ("targetsChildrenUnder13".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getTargetsChildrenUnder13());
        }
        if ("debuggable".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getDebuggable());
        }
        if ("usesCleartextTraffic".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getUsesCleartextTraffic());
        }
        if ("allowBackup".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getAllowBackup());
        }
        if ("atsAllowsArbitraryLoads".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getAtsAllowsArbitraryLoads());
        }
        if ("hasSubscriptionModel".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasSubscriptionModel());
        }
        if ("hasRestorePurchasesVerified".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasRestorePurchasesVerified());
        }
        if ("metaLduEnabled".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getMetaLduEnabled());
        }
        if ("hasUgcOrAiContent".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasUgcOrAiContent());
        }
        if ("hasContentModerationFlow".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasContentModerationFlow());
        }
        return false;
    }

    private boolean hasPermission(ScanRequestDTO request, String permission) {
        if (request.getPermissions() == null) {
            return false;
        }
        for (String p : request.getPermissions()) {
            if (permission.equalsIgnoreCase(p)) {
                return true;
            }
        }
        return false;
    }

    private boolean hasSdkCategory(List<DetectedSdkVO> sdks, String category) {
        for (DetectedSdkVO sdk : sdks) {
            if (category.equalsIgnoreCase(sdk.getSdkCategory())) {
                return true;
            }
        }
        return false;
    }

    private boolean hasSdkCode(List<DetectedSdkVO> sdks, String code) {
        for (DetectedSdkVO sdk : sdks) {
            if (code.equalsIgnoreCase(sdk.getSdkCode())) {
                return true;
            }
        }
        return false;
    }

    private boolean hasAnySdkCode(List<DetectedSdkVO> sdks, JsonNode codeArray) {
        if (codeArray == null || !codeArray.isArray()) {
            return false;
        }
        for (JsonNode node : codeArray) {
            if (hasSdkCode(sdks, node.asText())) {
                return true;
            }
        }
        return false;
    }

    private List<String> findSdkNamesByCategory(List<DetectedSdkVO> sdks, String category) {
        List<String> names = new ArrayList<String>();
        for (DetectedSdkVO sdk : sdks) {
            if (category.equalsIgnoreCase(sdk.getSdkCategory())) {
                names.add(sdk.getSdkName());
            }
        }
        return names;
    }

    private List<String> collectRequiredAdDomains(List<DetectedSdkVO> sdks) {
        Set<String> domains = new LinkedHashSet<String>();
        for (DetectedSdkVO sdk : sdks) {
            if (sdk.getAppAdsTxtDomain() != null && !sdk.getAppAdsTxtDomain().isBlank()) {
                domains.add(sdk.getAppAdsTxtDomain());
            }
        }
        return new ArrayList<String>(domains);
    }

    private boolean hasEntitlement(ScanRequestDTO request, String entitlement) {
        if (request.getEntitlements() == null) {
            return false;
        }
        for (String item : request.getEntitlements()) {
            if (entitlement.equalsIgnoreCase(item)) {
                return true;
            }
        }
        return false;
    }

    private ComplianceFindingVO renderItem(
            RuleDefinitionModel rule,
            Map<String, String> params,
            String status,
            RuleEngineSnapshot snapshot,
            String locale) {
        ComplianceFindingVO vo = new ComplianceFindingVO();
        vo.setRuleCode(rule.getRuleCode());
        vo.setSeoSlug(rule.getSeoSlug());
        vo.setPillar(rule.getPillar());
        vo.setSeverity(rule.getSeverity());
        vo.setStatus(status);
        vo.setGuidelineRef(rule.getGuidelineRef());
        vo.setOfficialDocUrl(rule.getOfficialDocUrl());
        vo.setFreePreview(rule.getFreePreview());
        vo.setParams(params);
        RuleI18nModel i18n = snapshot.resolveI18n(rule.getId(), locale);
        if (i18n != null) {
            String rawTitle = applyTemplate(i18n.getTitle(), params);
            vo.setTitle(cleanUnresolvedPlaceholders(rawTitle));
            vo.setSummary(cleanUnresolvedPlaceholders(applyTemplate(i18n.getSummary(), params)));
            vo.setRemediationStepsMd(applyTemplate(i18n.getRemediationStepsMd(), params));
            vo.setAppealHint(applyTemplate(i18n.getAppealHint(), params));
        } else {
            vo.setTitle(rule.getRuleCode());
        }
        return vo;
    }

    private String applyTemplate(String text, Map<String, String> params) {
        if (text == null || params == null || params.isEmpty()) {
            return text;
        }
        String rendered = text;
        for (Map.Entry<String, String> entry : params.entrySet()) {
            rendered = rendered.replace("{{" + entry.getKey() + "}}", entry.getValue());
        }
        return rendered;
    }

    private String cleanUnresolvedPlaceholders(String text) {
        if (text == null) {
            return null;
        }
        return text.replaceAll("\\s*[（(]\\{\\{[^}]+\\}\\}[）)]", "").replaceAll("\\{\\{[^}]+\\}\\}", "");
    }

    @Getter
    public static final class EvaluationResult {
        private final List<ComplianceFindingVO> findings;
        private final List<ComplianceFindingVO> passedChecks;

        public EvaluationResult(List<ComplianceFindingVO> findings, List<ComplianceFindingVO> passedChecks) {
            this.findings = findings;
            this.passedChecks = passedChecks;
        }
    }
}
