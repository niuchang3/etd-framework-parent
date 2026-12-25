package org.etd.compliance.engine.evaluator;

import static org.etd.compliance.engine.evaluator.RuleConditions.readBooleanFlag;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.core.CheckReason;
import org.etd.compliance.engine.model.ScanFacts;

/** 问卷开关、协议及深链声明。每个枚举项绑定一个目录类型，独立给出判断和证据引用。 */
@RequiredArgsConstructor
public enum ConfigurationEvaluator implements RuleEvaluator {

    BOOLEAN_CONFIG_CONFLICT(ComplianceEngineConstant.EVAL_BOOLEAN_CONFIG_CONFLICT) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            JsonNode cond = context.rule().getCondition();
            ScanFacts request = context.facts();
            // 触发条件已由 RulePrerequisites 核对，这里仅判断被要求或禁止的值。
            if (cond.has("forbiddenTrueFlag")) {
                boolean enabled = readBooleanFlag(request, cond.path("forbiddenTrueFlag").asText());
                return context.decide(enabled ? CheckReason.VIOLATION : CheckReason.VERIFIED);
            }
            if (cond.has("requireQuestionnaireTrue")) {
                boolean confirmed = readBooleanFlag(request, cond.path("requireQuestionnaireTrue").asText());
                return context.decide(confirmed ? CheckReason.VERIFIED : CheckReason.VIOLATION);
            }
            if (cond.has("hasSdkCode") && cond.has("forbiddenTrueConfigKey")) {
                boolean enabled = Boolean.TRUE.equals(request.getFacebookAutoLogAppEventsEnabled());
                return context.decide(enabled ? CheckReason.VIOLATION : CheckReason.VERIFIED);
            }
            if (cond.has("forbiddenAdMobAppIdPrefix")) {
                String prefix = cond.path("forbiddenAdMobAppIdPrefix").asText();
                boolean forbidden = request.getAdMobAppId().trim().startsWith(prefix);
                return context.decide(forbidden ? CheckReason.VIOLATION : CheckReason.VERIFIED);
            }
            return context.decide(CheckReason.EXECUTION);
        }
    },

    SCHEME_CHECK(ComplianceEngineConstant.EVAL_SCHEME_CHECK) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            JsonNode cond = context.rule().getCondition();
            ScanFacts request = context.facts();
            String field = cond.path("checkField").asText();
            List<String> source = "backgroundModes".equals(field) ? request.getBackgroundModes() : request.getQuerySchemes();
            if (source == null || source.isEmpty()) {
                return context.verifyCompleteness(source != null);
            }
            List<String> matched = new ArrayList<>();
            for (JsonNode watched : cond.path("watchedValues")) {
                String target = watched.asText();
                for (String val : source) {
                    if (target.equalsIgnoreCase(val) && !matched.contains(val)) {
                        matched.add(val);
                    }
                }
            }
            if (matched.isEmpty()) {
                return context.decide(CheckReason.VERIFIED);
            }
            Map<String, String> params = new HashMap<>();
            params.put("matchedValues", String.join(", ", matched));
            return context.violation(params);
        }
    },

    DEEPLINK_SCHEME_AUDIT(ComplianceEngineConstant.EVAL_DEEPLINK_SCHEME_AUDIT) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            ScanFacts request = context.facts();
            List<String> issues = new ArrayList<>();
            List<String> riskySchemes = List.of(
                    "myapp", "example", "test", "demo", "exp", "app", "open", "pay", "localhost", "your_scheme");
            if (request.getRegisteredUrlSchemes() != null) {
                for (String scheme : request.getRegisteredUrlSchemes()) {
                    if (scheme == null || scheme.isBlank()) {
                        continue;
                    }
                    String lower = scheme.trim().toLowerCase(Locale.ROOT);
                    if (riskySchemes.contains(lower) || lower.contains("your_app_id") || lower.contains("placeholder")) {
                        issues.add("risky/placeholder scheme: " + scheme + "://");
                    }
                }
            }
            if (request.getUnverifiedHttpLinkHosts() != null && !request.getUnverifiedHttpLinkHosts().isEmpty()) {
                issues.add("missing android:autoVerify=true for hosts: "
                        + String.join(", ", request.getUnverifiedHttpLinkHosts()));
            }
            if (issues.isEmpty()) {
                return context.verifyCompleteness(request.getRegisteredUrlSchemes() != null && request.getUnverifiedHttpLinkHosts() != null);
            }
            Map<String, String> params = new HashMap<>();
            params.put("deepLinkIssues", String.join("; ", issues));
            return context.violation(params);
        }
    };

    /** 规则目录使用的显式类型编码。 */
    @Getter
    private final String type;
}
