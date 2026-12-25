package org.etd.compliance.engine.evaluator;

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
import org.etd.compliance.engine.model.ScanFacts;

/** 广告标识、归因与儿童广告。每个枚举项绑定一个目录类型，独立给出判断和证据引用。 */
@RequiredArgsConstructor
public enum AdvertisingEvaluator implements RuleEvaluator {

    AD_ID_POLICY_CHECK(ComplianceEngineConstant.EVAL_AD_ID_POLICY_CHECK) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            JsonNode cond = context.rule().getCondition();
            ScanFacts request = context.facts();
            List<DetectedSdkVO> detectedSdks = context.sdks();
            String adIdPerm = cond.path("adIdPermission").asText();
            boolean hasAdIdPerm = hasPermission(request, adIdPerm);
            if (Boolean.TRUE.equals(request.getTargetsChildrenUnder13()) && hasAdIdPerm) {
                return context.decide(CheckReason.VIOLATION);
            }
            boolean hasAdNetwork = hasSdkCategory(detectedSdks, ComplianceEngineConstant.CATEGORY_AD_NETWORK);
            Integer targetSdk = request.getTargetSdkVersion();
            if (hasAdNetwork && !Boolean.TRUE.equals(request.getTargetsChildrenUnder13())
                    && targetSdk != null && targetSdk >= 33 && !hasAdIdPerm) {
                return context.decide(CheckReason.VIOLATION);
            }
            return context.verifyCompleteness(request.getRawDependencies() != null && request.getTargetSdkVersion() != null);
        }
    },

    FAMILIES_ADS_WHITELIST(ComplianceEngineConstant.EVAL_FAMILIES_ADS_WHITELIST) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            JsonNode cond = context.rule().getCondition();
            ScanFacts request = context.facts();
            List<DetectedSdkVO> detectedSdks = context.sdks();
            if (!Boolean.TRUE.equals(request.getTargetsChildrenUnder13())) {
                return context.decide(CheckReason.VERIFIED);
            }
            Set<String> certified = new LinkedHashSet<>();
            JsonNode listNode = cond.path("certifiedSdkCodes");
            if (listNode.isArray()) {
                for (JsonNode item : listNode) {
                    certified.add(item.asText().toLowerCase(Locale.ROOT));
                }
            }
            List<String> nonCertified = new ArrayList<>();
            for (DetectedSdkVO sdk : detectedSdks) {
                if (!ComplianceEngineConstant.CATEGORY_AD_NETWORK.equalsIgnoreCase(sdk.getSdkCategory())) {
                    continue;
                }
                if (!certified.contains(sdk.getSdkCode().toLowerCase(Locale.ROOT))) {
                    nonCertified.add(sdk.getSdkName());
                }
            }
            if (nonCertified.isEmpty()) {
                return context.decide(CheckReason.VERIFIED);
            }
            Map<String, String> params = new HashMap<>();
            params.put("nonCertifiedSdks", String.join(", ", nonCertified));
            return context.violation(params);
        }
    },

    AD_TEST_MODE_CHECK(ComplianceEngineConstant.EVAL_AD_TEST_MODE_CHECK) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            ScanFacts request = context.facts();
            List<String> indicators = request.getAdTestModeIndicators();
            if (indicators == null || indicators.isEmpty()) {
                return context.verifyCompleteness(request.getAdTestModeIndicators() != null);
            }
            Map<String, String> params = new HashMap<>();
            params.put("adTestIndicators", String.join(", ", indicators));
            return context.violation(params);
        }
    },

    PRIVACY_SANDBOX_ADATTRIBUTION(ComplianceEngineConstant.EVAL_PRIVACY_SANDBOX_ADATTRIBUTION) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            ScanFacts request = context.facts();
            List<DetectedSdkVO> detectedSdks = context.sdks();
            if (!hasSdkCategory(detectedSdks, ComplianceEngineConstant.CATEGORY_AD_NETWORK)) {
                return context.verifyCompleteness(request.getRawDependencies() != null);
            }
            if (ComplianceEngineConstant.PLATFORM_IOS.equalsIgnoreCase(request.getPlatform())) {
                Map<String, String> keys = request.getManifestKeys();
                boolean hasEndpoint = keys != null && keys.containsKey("NSAdvertisingAttributionReportEndpoint")
                        && !keys.get("NSAdvertisingAttributionReportEndpoint").isBlank();
                if (!hasEndpoint) {
                    Map<String, String> params = new HashMap<>();
                    params.put("detail", "NSAdvertisingAttributionReportEndpoint (AdAttributionKit / SKAN 4.0)");
                    return context.violation(params);
                }
                return context.verifyCompleteness(request.getRawDependencies() != null);
            }
            if (ComplianceEngineConstant.PLATFORM_ANDROID.equalsIgnoreCase(request.getPlatform())) {
                boolean hasAdServices = hasPermission(request, "android.permission.ACCESS_ADSERVICES_AD_ID")
                        || hasPermission(request, "android.permission.ACCESS_ADSERVICES_ATTRIBUTION")
                        || hasPermission(request, "android.permission.ACCESS_ADSERVICES_TOPICS");
                if (hasAdServices) {
                    Map<String, String> params = new HashMap<>();
                    params.put("detail", "ACCESS_ADSERVICES_* permissions detected (Google Privacy Sandbox on Android)");
                    return context.violation(params);
                }
            }
            return context.verifyCompleteness(request.getRawDependencies() != null);
        }
    },

    MISSING_SKADNETWORK(ComplianceEngineConstant.EVAL_MISSING_SKADNETWORK) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            JsonNode cond = context.rule().getCondition();
            ScanFacts request = context.facts();
            List<DetectedSdkVO> detectedSdks = context.sdks();
            if (!hasSdkCategory(detectedSdks, cond.path("hasSdkCategory").asText())) {
                return context.decide(CheckReason.VERIFIED);
            }
            String attKey = cond.path("requirePlistKey").asText();
            Map<String, String> keys = request.getManifestKeys();
            boolean missingAtt = !attKey.isEmpty()
                    && (keys == null || !keys.containsKey(attKey) || keys.get(attKey) == null || keys.get(attKey).isBlank());
            if (missingAtt || hasMissingSkAdNetworks(request, detectedSdks)) {
                return context.decide(CheckReason.VIOLATION);
            }
            return context.decide(CheckReason.VERIFIED);
        }
    };

    /** 规则目录使用的显式类型编码。 */
    @Getter
    private final String type;

    private static boolean hasMissingSkAdNetworks(ScanFacts request, List<DetectedSdkVO> detectedSdks) {
        Set<String> present = new LinkedHashSet<>();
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
}
