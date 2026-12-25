package org.etd.compliance.engine.evaluator;

import static org.etd.compliance.engine.evaluator.RuleConditions.hasPermission;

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
import org.etd.compliance.engine.controller.vo.StoreApiProbeVO;
import org.etd.compliance.engine.core.CheckReason;
import org.etd.compliance.engine.model.ScanFacts;

/** 商店后台、账号和行业要求。每个枚举项绑定一个目录类型，独立给出判断和证据引用。 */
@RequiredArgsConstructor
public enum StoreEvaluator implements RuleEvaluator {

    STORE_API_PROBE_CHECK(ComplianceEngineConstant.EVAL_STORE_API_PROBE_CHECK) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            JsonNode cond = context.rule().getCondition();
            StoreApiProbeVO storeApiProbe = context.store();
            if (storeApiProbe == null || !storeApiProbe.isConnected()) {
                return context.decide(CheckReason.STORE);
            }
            String checkType = cond.path("checkType").asText("");
            if (ComplianceEngineConstant.CHECK_APPLE_IAP.equals(checkType)) {
                return evaluateProducts(context, storeApiProbe);
            }
            if (ComplianceEngineConstant.CHECK_GOOGLE_VITALS.equals(checkType)) {
                return evalGoogleVitalsThreshold(context, cond, storeApiProbe);
            }
            return context.decide(CheckReason.EXECUTION);
        }
    },

    PLAY_ORG_ACCOUNT_REQUIRED(ComplianceEngineConstant.EVAL_PLAY_ORG_ACCOUNT_REQUIRED) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            ScanFacts request = context.facts();
            if (!Boolean.TRUE.equals(request.getIsNewPersonalPlayAccount())) {
                return context.verifyCompleteness(request.getVerticalCategories() != null && request.getIsNewPersonalPlayAccount() != null);
            }
            List<String> sensitiveVerticals = new ArrayList<>();
            if (request.getVerticalCategories() != null) {
                for (String v : request.getVerticalCategories()) {
                    if ("FINANCE_CRYPTO".equalsIgnoreCase(v) || "HEALTH".equalsIgnoreCase(v)
                            || "GOVERNMENT".equalsIgnoreCase(v)) {
                        sensitiveVerticals.add(v.toUpperCase(Locale.ROOT));
                    }
                }
            }
            if (hasPermission(request, "android.permission.BIND_VPN_SERVICE")) {
                sensitiveVerticals.add("VPN");
            }
            if (sensitiveVerticals.isEmpty()) {
                return context.verifyCompleteness(request.getVerticalCategories() != null && request.getIsNewPersonalPlayAccount() != null);
            }
            Map<String, String> params = new HashMap<>();
            params.put("verticals", String.join(", ", sensitiveVerticals));
            return context.violation(params);
        }
    },

    VERTICAL_COMPLIANCE_CHECK(ComplianceEngineConstant.EVAL_VERTICAL_COMPLIANCE_CHECK) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            ScanFacts request = context.facts();
            Set<String> verticals = new LinkedHashSet<>();
            if (request.getVerticalCategories() != null) {
                for (String v : request.getVerticalCategories()) {
                    if (v != null && !v.isBlank()) {
                        verticals.add(v.trim().toUpperCase(Locale.ROOT));
                    }
                }
            }
            if (request.getPermissions() != null) {
                for (String perm : request.getPermissions()) {
                    if (perm != null && perm.toLowerCase(Locale.ROOT).startsWith("android.permission.health.")) {
                        verticals.add("HEALTH");
                    }
                }
            }
            if (verticals.isEmpty()) {
                return context.decide(request.getVerticalCategories() == null ? CheckReason.QUESTION : CheckReason.SCENARIO);
            }
            Map<String, String> params = new HashMap<>();
            params.put("verticals", String.join(", ", verticals));
            return context.review(params);
        }
    },

    TEMPLATE_SPAM_CHECK(ComplianceEngineConstant.EVAL_TEMPLATE_SPAM_CHECK) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            ScanFacts request = context.facts();
            List<String> indicators = new ArrayList<>();
            if (request.getTemplateSpamIndicators() != null) {
                indicators.addAll(request.getTemplateSpamIndicators());
            }
            String appId = request.getAppIdentifier();
            if (appId != null) {
                String lower = appId.toLowerCase(Locale.ROOT);
                if (lower.startsWith("com.example.") || lower.startsWith("com.company.")
                        || lower.startsWith("com.mycompany.") || lower.startsWith("com.template.")) {
                    indicators.add("default template package prefix: " + appId);
                }
            }
            if (indicators.isEmpty()) {
                return context.verifyCompleteness(request.getTemplateSpamIndicators() != null);
            }
            Map<String, String> params = new HashMap<>();
            params.put("spamIndicators", String.join(", ", indicators));
            return context.review(params);
        }
    };

    /** 规则目录使用的显式类型编码。 */
    @Getter
    private final String type;

    private static final Set<String> BLOCKED_STATES = Set.of("MISSING_METADATA", "DEVELOPER_ACTION_NEEDED");
    private static final Set<String> SUBMITTED_STATES = Set.of("APPROVED", "IN_REVIEW", "WAITING_FOR_REVIEW");

    /** 商品目录不代表本次送审清单，未关联的历史商品不得触发违规。 */
    private static RuleDecision evaluateProducts(RuleContext context, StoreApiProbeVO store) {
        List<String> ids = context.facts().getReviewIapProductIds();
        if (ids == null || ids.isEmpty()) {
            return context.decide(CheckReason.QUESTION);
        }
        boolean matched = store.isIapQueryComplete();
        List<String> blocked = new ArrayList<>();
        for (String id : ids) {
            String state = store.getIapProductStates().get(id);
            if (state != null && BLOCKED_STATES.contains(state)) {
                blocked.add(id + " (" + state + ")");
            }
            matched &= state != null && SUBMITTED_STATES.contains(state);
        }
        if (!blocked.isEmpty()) {
            String products = String.join(", ", blocked);
            Map<String, String> params = Map.of("unsubmittedProducts", products);
            return context.violation(params);
        }
        if (!matched || store.getErrorMessage() != null) {
            return incomplete(context, store);
        }
        if (!Boolean.TRUE.equals(context.facts().getHasIapProductsSubmittedVerified())) {
            return context.decide(CheckReason.QUESTION);
        }
        return context.decide(CheckReason.VERIFIED);
    }

    private static RuleDecision incomplete(RuleContext context, StoreApiProbeVO store) {
        return context.decide(store.getErrorMessage() == null ? CheckReason.STORE : CheckReason.PROBE);
    }

    private static RuleDecision evalGoogleVitalsThreshold(RuleContext context,
            JsonNode cond, StoreApiProbeVO storeApiProbe) {
        double maxCrash = cond.required("maxCrashRate").doubleValue();
        double maxAnr = cond.required("maxAnrRate").doubleValue();
        List<String> breaches = new ArrayList<>();
        Double crashRate = storeApiProbe.getUserPerceivedCrashRate();
        if (crashRate != null && crashRate > maxCrash) {
            breaches.add(String.format(Locale.ROOT, "crashRate=%.2f%% (>%.2f%%)",
                    crashRate * 100.0D, maxCrash * 100.0D));
        }
        Double anrRate = storeApiProbe.getUserPerceivedAnrRate();
        if (anrRate != null && anrRate > maxAnr) {
            breaches.add(String.format(Locale.ROOT, "anrRate=%.2f%% (>%.2f%%)",
                    anrRate * 100.0D, maxAnr * 100.0D));
        }
        if (breaches.isEmpty() && (crashRate == null || anrRate == null || storeApiProbe.getErrorMessage() != null)) {
            return incomplete(context, storeApiProbe);
        }
        if (breaches.isEmpty()) {
            return context.decide(CheckReason.VERIFIED);
        }
        Map<String, String> params = new HashMap<>();
        params.put("vitalsBreaches", String.join("; ", breaches));
        return context.violation(params);
    }
}
