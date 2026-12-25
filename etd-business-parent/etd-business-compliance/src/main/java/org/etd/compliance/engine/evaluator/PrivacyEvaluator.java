package org.etd.compliance.engine.evaluator;

import org.etd.compliance.engine.constant.SdkCatalogCode;
import org.etd.compliance.engine.model.SdkKnowledge.Policy;
import static org.etd.compliance.engine.evaluator.RuleConditions.hasAnySdkCategory;
import static org.etd.compliance.engine.evaluator.RuleConditions.hasAnySdkCode;
import static org.etd.compliance.engine.evaluator.RuleConditions.hasPermission;
import static org.etd.compliance.engine.evaluator.RuleConditions.hasSdkCategory;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.controller.vo.DetectedSdkVO;
import org.etd.compliance.engine.core.CheckReason;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.model.ScanFacts;
import org.etd.compliance.engine.model.SdkCatalogModel;

/** 隐私清单、用途说明与授权披露。每个枚举项绑定一个目录类型，独立给出判断和证据引用。 */
@RequiredArgsConstructor
public enum PrivacyEvaluator implements RuleEvaluator {

    MISSING_MANIFEST_KEY(ComplianceEngineConstant.EVAL_MISSING_MANIFEST_KEY) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            JsonNode cond = context.rule().getCondition();
            ScanFacts request = context.facts();
            List<DetectedSdkVO> detectedSdks = context.sdks();
            if (cond.has("checkField") && "hasPrivacyManifest".equals(cond.path("checkField").asText())) {
                return context.decide(Boolean.TRUE.equals(request.getHasPrivacyManifest())
                        ? CheckReason.VERIFIED : CheckReason.VIOLATION);
            }
            if (cond.has("requiredPlistKeys")) {
                Map<String, String> keys = request.getManifestKeys();
                for (JsonNode keyNode : cond.path("requiredPlistKeys")) {
                    String key = keyNode.asText();
                    if (keys == null || !keys.containsKey(key) || keys.get(key) == null || keys.get(key).isBlank()) {
                        Map<String, String> params = new HashMap<>();
                        params.put("missingKey", key);
                        return context.violation(params);
                    }
                }
                return context.decide(CheckReason.VERIFIED);
            }
            if (cond.has("requireCmpForSdks")
                    || cond.has("requireCmpForCategories")
                    || cond.has("requireConsentModeV2ForSdks")) {
                return evalEeaConsentRequirements(context, cond, request, detectedSdks);
            }
            return context.decide(CheckReason.EXECUTION);
        }
    },

    MISSING_PURPOSE_STRING(ComplianceEngineConstant.EVAL_MISSING_PURPOSE_STRING) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            ScanFacts request = context.facts();
            List<String> missingKeys = request.getMissingPurposeStrings();
            if (missingKeys == null || missingKeys.isEmpty()) {
                return context.verifyCompleteness(request.getMissingPurposeStrings() != null);
            }
            Map<String, String> params = new HashMap<>();
            params.put("missingPurposeStrings", String.join(", ", missingKeys));
            return context.violation(params);
        }
    },

    REQUIRED_REASON_API_CHECK(ComplianceEngineConstant.EVAL_REQUIRED_REASON_API_CHECK) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            JsonNode cond = context.rule().getCondition();
            ScanFacts request = context.facts();
            List<DetectedSdkVO> detectedSdks = context.sdks();
            RuleEngineSnapshot snapshot = context.snapshot();
            Set<String> required = collectRequiredReasonApiCategories(detectedSdks, snapshot);
            if (request.getDetectedRequiredReasonApis() != null) {
                for (String apiCat : request.getDetectedRequiredReasonApis()) {
                    if (apiCat != null && !apiCat.isBlank()) {
                        required.add(apiCat.trim());
                    }
                }
            }
            String targetCategory = cond.path("targetCategory").asText();
            Set<String> declared = normalizeDeclaredApis(request.getDeclaredRequiredReasonApis());
            List<String> missing = new ArrayList<>();
            for (String category : required) {
                if (!targetCategory.isEmpty() && !targetCategory.equalsIgnoreCase(category)) {
                    continue;
                }
                if (!declared.contains(category.toLowerCase(Locale.ROOT))) {
                    missing.add(category);
                }
            }
            if (missing.isEmpty()) {
                return context.verifyCompleteness(request.getDetectedRequiredReasonApis() != null && request.getRawDependencies() != null);
            }
            Map<String, String> params = new HashMap<>();
            params.put("missingCategories", String.join(", ", missing));
            return context.violation(params);
        }
    },

    PLIST_DESCRIPTION_QUALITY(ComplianceEngineConstant.EVAL_PLIST_DESCRIPTION_QUALITY) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            JsonNode cond = context.rule().getCondition();
            ScanFacts request = context.facts();
            Map<String, String> keys = request.getManifestKeys();
            if (keys == null || keys.isEmpty()) {
                return context.verifyCompleteness(keys != null);
            }
            int minLen = cond.path("minLength").asInt(15);
            List<String> weakKeys = new ArrayList<>();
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
                return context.decide(CheckReason.VERIFIED);
            }
            Map<String, String> params = new HashMap<>();
            params.put("weakKeys", String.join(", ", weakKeys));
            return context.violation(params);
        }
    },

    PROMINENT_DISCLOSURE(ComplianceEngineConstant.EVAL_PROMINENT_DISCLOSURE) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            ScanFacts request = context.facts();
            if (Boolean.TRUE.equals(request.getHasProminentDisclosure())) {
                return context.decide(CheckReason.VERIFIED);
            }
            List<String> sensitive = List.of(
                    "android.permission.ACCESS_FINE_LOCATION",
                    "android.permission.ACCESS_COARSE_LOCATION",
                    "android.permission.ACCESS_BACKGROUND_LOCATION",
                    "android.permission.READ_CONTACTS",
                    "android.permission.CAMERA",
                    "android.permission.RECORD_AUDIO",
                    "android.permission.READ_MEDIA_IMAGES",
                    "android.permission.READ_MEDIA_VIDEO",
                    "android.permission.QUERY_ALL_PACKAGES");
            List<String> matched = new ArrayList<>();
            for (String perm : sensitive) {
                if (hasPermission(request, perm)) {
                    matched.add(perm.replace("android.permission.", ""));
                }
            }
            if (matched.isEmpty()) {
                return context.decide(CheckReason.VERIFIED);
            }
            Map<String, String> params = new HashMap<>();
            params.put("sensitivePermissions", String.join(", ", matched));
            return context.violation(params);
        }
    },

    IOS_LOCAL_NETWORK(ComplianceEngineConstant.EVAL_IOS_LOCAL_NETWORK) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            ScanFacts request = context.facts();
            List<String> bonjour = request.getBonjourServices();
            if (bonjour == null || bonjour.isEmpty()) {
                return context.verifyCompleteness(bonjour != null);
            }
            Map<String, String> keys = request.getManifestKeys();
            boolean hasDesc = keys != null
                    && keys.containsKey("NSLocalNetworkUsageDescription")
                    && !keys.get("NSLocalNetworkUsageDescription").isBlank();
            if (hasDesc) {
                return context.decide(CheckReason.VERIFIED);
            }
            Map<String, String> params = new HashMap<>();
            params.put("bonjourServices", String.join(", ", bonjour));
            return context.violation(params);
        }
    };

    /** 规则目录使用的显式类型编码。 */
    @Getter
    private final String type;

    private static RuleDecision evalEeaConsentRequirements(RuleContext context,
            JsonNode cond, ScanFacts request, List<DetectedSdkVO> detectedSdks) {
        boolean needsCmp = hasAnySdkCode(detectedSdks, cond.path("requireCmpForSdks"))
                || hasAnySdkCategory(detectedSdks, cond.path("requireCmpForCategories"));
        boolean needsV2 = hasAnySdkCode(detectedSdks, cond.path("requireConsentModeV2ForSdks"));
        if (!needsCmp && !needsV2) {
            return context.decide(CheckReason.VERIFIED);
        }
        String cmpCategory = cond.path("requireAnySdkCategory").asText(ComplianceEngineConstant.CATEGORY_CMP);
        boolean missingCmp = needsCmp && !hasSdkCategory(detectedSdks, cmpCategory);
        boolean missingV2 = needsV2 && !Boolean.TRUE.equals(request.getHasConsentModeV2Keys());
        if (missingCmp || missingV2) {
            return context.decide(CheckReason.VIOLATION);
        }
        return context.decide(CheckReason.VERIFIED);
    }

    private static Set<String> normalizeDeclaredApis(List<String> declaredApis) {
        Set<String> set = new LinkedHashSet<>();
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

    private static Set<String> collectRequiredReasonApiCategories(
            List<DetectedSdkVO> detectedSdks, RuleEngineSnapshot snapshot) {
        Set<String> categories = new LinkedHashSet<>();
        for (DetectedSdkVO sdkVo : detectedSdks) {
            SdkCatalogModel model = snapshot.getSdkByCode().get(sdkVo.getSdkCode());
            if (model == null) {
                continue;
            }
            for (Policy policy : model.getPolicies()) {
                if (SdkCatalogCode.REQUIRED_REASON.equals(policy.policyKind())) {
                    categories.add(policy.policyValue());
                }
            }
        }
        return categories;
    }

    private static boolean containsForbiddenWord(String text, JsonNode words) {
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
}
