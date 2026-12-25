package org.etd.compliance.engine.evaluator;

import static org.etd.compliance.engine.evaluator.RuleConditions.containsMarket;
import static org.etd.compliance.engine.evaluator.RuleConditions.hasEntitlement;
import static org.etd.compliance.engine.evaluator.RuleConditions.readBooleanFlag;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.controller.vo.DetectedSdkVO;
import org.etd.compliance.engine.core.CheckReason;
import org.etd.compliance.engine.model.ScanFacts;

/** SDK 组合、豁免和签名。每个枚举项绑定一个目录类型，独立给出判断和证据引用。 */
@RequiredArgsConstructor
public enum SdkEvaluator implements RuleEvaluator {

    SDK_CONFLICT(ComplianceEngineConstant.EVAL_SDK_CONFLICT) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            JsonNode cond = context.rule().getCondition();
            ScanFacts request = context.facts();
            List<DetectedSdkVO> detectedSdks = context.sdks();
            if (cond.has("hasSdkCode") && cond.has("requireFlagFalse")) {
                // 单 SDK 与标志的组合尚无对应评估分支，不允许默认通过。
                return context.decide(CheckReason.EXECUTION);
            }
            if (cond.has("hasAnySdk") && cond.has("requireFlagFalse")) {
                // SDK 触发范围由前置检查统一匹配，仅判断问卷约束。
                boolean confirmed = readBooleanFlag(request, cond.path("requireFlagFalse").asText());
                return context.decide(confirmed ? CheckReason.VERIFIED : CheckReason.VIOLATION);
            }
            if (cond.has("hasSdkCode") && cond.has("whenQuestionnaireTrue")) {
                // 该组合的两个条件均已命中。
                return context.decide(CheckReason.VIOLATION);
            }
            if (!cond.has("hasSdkCategory")) {
                return context.decide(CheckReason.EXECUTION);
            }
            List<String> matchedNames = findSdkNamesByCategory(detectedSdks, cond.path("hasSdkCategory").asText());
            if (matchedNames.isEmpty()) {
                return context.decide(CheckReason.VERIFIED);
            }
            if (cond.has("requireFlagFalse") && readBooleanFlag(request, cond.path("requireFlagFalse").asText())) {
                return context.decide(CheckReason.VERIFIED);
            }
            if (hasExemptEntitlement(cond, request) || isExemptByFlag(cond, request)) {
                return context.decide(CheckReason.VERIFIED);
            }
            Map<String, String> params = new HashMap<>();
            params.put("detectedSdks", String.join(", ", matchedNames));
            return context.violation(params);
        }
    },

    IOS_SDK_SIGNATURE(ComplianceEngineConstant.EVAL_IOS_SDK_SIGNATURE) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            ScanFacts request = context.facts();
            List<String> unsigned = request.getUnsignedSdkFrameworks();
            if (unsigned == null || unsigned.isEmpty()) {
                return context.verifyCompleteness(request.getUnsignedSdkFrameworks() != null);
            }
            Map<String, String> params = new HashMap<>();
            params.put("unsignedFrameworks", String.join(", ", unsigned));
            return context.violation(params);
        }
    },

    MISSING_ENTITLEMENT(ComplianceEngineConstant.EVAL_MISSING_ENTITLEMENT) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            JsonNode cond = context.rule().getCondition();
            ScanFacts request = context.facts();
            List<String> matched = new ArrayList<>();
            for (JsonNode item : cond.path("detectAnyEntitlement")) {
                String entitlement = item.asText();
                if (hasEntitlement(request, entitlement)) {
                    matched.add(entitlement);
                }
            }
            if (matched.isEmpty()) {
                return context.decide(CheckReason.VERIFIED);
            }
            Map<String, String> params = new HashMap<>();
            params.put("matchedEntitlements", String.join(", ", matched));
            return context.violation(params);
        }
    };

    /** 规则目录使用的显式类型编码。 */
    @Getter
    private final String type;

    private static boolean isExemptByFlag(JsonNode cond, ScanFacts request) {
        String flagField = cond.path("unlessFlagTrue").asText();
        if (flagField.isEmpty() || !readBooleanFlag(request, flagField)) {
            return false;
        }
        JsonNode marketsNode = cond.path("unlessFlagMarkets");
        if (!marketsNode.isArray() || marketsNode.isEmpty()) {
            return true;
        }
        List<String> reqMarkets = request.getTargetMarkets();
        if (reqMarkets == null || reqMarkets.isEmpty()) {
            return false;
        }
        for (JsonNode item : marketsNode) {
            if (containsMarket(reqMarkets, item.asText())) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasExemptEntitlement(JsonNode cond, ScanFacts request) {
        String single = cond.path("unlessHasEntitlement").asText();
        if (!single.isEmpty() && hasEntitlement(request, single)) {
            return true;
        }
        JsonNode listNode = cond.path("unlessHasEntitlements");
        if (listNode.isArray()) {
            for (JsonNode item : listNode) {
                if (hasEntitlement(request, item.asText())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static List<String> findSdkNamesByCategory(List<DetectedSdkVO> sdks, String category) {
        List<String> names = new ArrayList<>();
        for (DetectedSdkVO sdk : sdks) {
            if (category.equalsIgnoreCase(sdk.getSdkCategory())) {
                names.add(sdk.getSdkName());
            }
        }
        return names;
    }
}
