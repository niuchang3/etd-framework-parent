package org.etd.compliance.engine.core;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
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
import org.springframework.stereotype.Component;

/** 4 大支柱确定性合规规则评估引擎，支持按平台与目标市场动态过滤及多语言渲染。 */
@Component
public class ComplianceRuleEngine {

    /** 执行全部适用规则，返回命中问题列表与通过规则数量。 */
    public EvaluationResult evaluate(
            ScanRequestDTO request,
            List<DetectedSdkVO> detectedSdks,
            AppAdsTxtProbeVO probeResult,
            RuleEngineSnapshot snapshot,
            String locale) {
        List<ComplianceFindingVO> findings = new ArrayList<ComplianceFindingVO>();
        int passedCount = 0;

        for (RuleDefinitionModel rule : snapshot.getRules()) {
            if (!isApplicable(rule, request)) {
                continue;
            }
            Map<String, String> params = evaluateRule(rule, request, detectedSdks, probeResult);
            if (params == null) {
                passedCount++;
                continue;
            }
            findings.add(renderFinding(rule, params, snapshot, locale));
        }
        return new EvaluationResult(findings, passedCount);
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
            AppAdsTxtProbeVO probeResult) {
        String type = rule.getEvaluatorType();
        JsonNode cond = rule.getCondition();
        if (ComplianceEngineConstant.EVAL_MIN_TARGET_SDK.equals(type)) {
            return evalMinTargetSdk(cond, request);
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
            return evalAppAdsTxtCrossCheck(cond, request, detectedSdks, probeResult);
        }
        if (ComplianceEngineConstant.EVAL_MISSING_SKADNETWORK.equals(type)) {
            return evalMissingSkAdNetwork(cond, request, detectedSdks);
        }
        return null;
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

    private Map<String, String> evalMissingManifestKey(
            JsonNode cond, ScanRequestDTO request, List<DetectedSdkVO> detectedSdks) {
        if (cond.has("checkField") && "hasPrivacyManifest".equals(cond.path("checkField").asText())) {
            if (!Boolean.TRUE.equals(request.getHasPrivacyManifest())) {
                return new HashMap<String, String>();
            }
            return null;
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
            boolean hasTargetSdk = hasAnySdkCode(detectedSdks, cond.path("whenHasAnySdk"));
            if (!hasTargetSdk) {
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
        String category = cond.path("hasSdkCategory").asText();
        List<String> matchedNames = findSdkNamesByCategory(detectedSdks, category);
        if (matchedNames.isEmpty()) {
            return null;
        }
        String requiredEntitlement = cond.path("requiredEntitlement").asText();
        if (hasEntitlement(request, requiredEntitlement)) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("detectedSdks", String.join(", ", matchedNames));
        return params;
    }

    private Map<String, String> evalSdkConflict(
            JsonNode cond, ScanRequestDTO request, List<DetectedSdkVO> detectedSdks) {
        if (cond.has("hasSdkCode") && cond.has("whenQuestionnaireTrue")) {
            String sdkCode = cond.path("hasSdkCode").asText();
            if (hasSdkCode(detectedSdks, sdkCode)
                    && readQuestionnaireFlag(request, cond.path("whenQuestionnaireTrue").asText())) {
                return new HashMap<String, String>();
            }
            return null;
        }
        String category = cond.path("hasSdkCategory").asText();
        List<String> matchedNames = findSdkNamesByCategory(detectedSdks, category);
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
        if (cond.has("whenQuestionnaireTrue") && cond.has("requireQuestionnaireTrue")) {
            boolean whenFlag = readQuestionnaireFlag(request, cond.path("whenQuestionnaireTrue").asText());
            boolean reqFlag = readQuestionnaireFlag(request, cond.path("requireQuestionnaireTrue").asText());
            if (whenFlag && !reqFlag) {
                return new HashMap<String, String>();
            }
            return null;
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

    private Map<String, String> evalAppAdsTxtCrossCheck(
            JsonNode cond, ScanRequestDTO request, List<DetectedSdkVO> detectedSdks, AppAdsTxtProbeVO probeResult) {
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
                ? requiredDomains
                : probeResult.getMissingAdDomains();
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
        boolean missingSkan = hasMissingSkAdNetworks(request, detectedSdks);
        if (missingAtt || missingSkan) {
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

    private boolean readQuestionnaireFlag(ScanRequestDTO request, String fieldName) {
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

    private ComplianceFindingVO renderFinding(
            RuleDefinitionModel rule,
            Map<String, String> params,
            RuleEngineSnapshot snapshot,
            String locale) {
        ComplianceFindingVO vo = new ComplianceFindingVO();
        vo.setRuleCode(rule.getRuleCode());
        vo.setSeoSlug(rule.getSeoSlug());
        vo.setPillar(rule.getPillar());
        vo.setSeverity(rule.getSeverity());
        vo.setGuidelineRef(rule.getGuidelineRef());
        vo.setFreePreview(rule.getFreePreview());
        vo.setParams(params);
        RuleI18nModel i18n = snapshot.resolveI18n(rule.getId(), locale);
        if (i18n != null) {
            vo.setTitle(applyTemplate(i18n.getTitle(), params));
            vo.setSummary(applyTemplate(i18n.getSummary(), params));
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
            String placeholder = "{{" + entry.getKey() + "}}";
            rendered = rendered.replace(placeholder, entry.getValue());
        }
        return rendered;
    }

    @Getter
    public static final class EvaluationResult {
        private final List<ComplianceFindingVO> findings;
        private final int passedRuleCount;

        public EvaluationResult(List<ComplianceFindingVO> findings, int passedRuleCount) {
            this.findings = findings;
            this.passedRuleCount = passedRuleCount;
        }
    }
}
