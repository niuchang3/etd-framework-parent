package org.etd.compliance.engine.evaluator;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.core.CheckReason;
import org.etd.compliance.engine.model.ScanFacts;

/** 构建产物的已有检测标记与架构清单。每个枚举项绑定一个目录类型，独立给出判断和证据引用。 */
@RequiredArgsConstructor
public enum BinaryEvaluator implements RuleEvaluator {

    BINARY_HYGIENE_CHECK(ComplianceEngineConstant.EVAL_BINARY_HYGIENE_CHECK) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            JsonNode cond = context.rule().getCondition();
            ScanFacts request = context.facts();
            String flagCode = cond.path("flagCode").asText();
            if (flagCode.isEmpty()) {
                return context.decide(CheckReason.EXECUTION);
            }
            List<String> matched = matchBinaryHygieneFlags(request.getBinaryHygieneFlags(), flagCode);
            if (matched.isEmpty()) {
                return context.verifyCompleteness(request.getBinaryHygieneFlags() != null);
            }
            Map<String, String> params = new HashMap<>();
            params.put("hygieneDetail", String.join("; ", matched));
            return context.violation(params);
        }
    },

    NATIVE_LIB_CHECK(ComplianceEngineConstant.EVAL_NATIVE_LIB_CHECK) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            JsonNode cond = context.rule().getCondition();
            ScanFacts request = context.facts();
            boolean hasNative = Boolean.TRUE.equals(request.getHasNativeSoLibs())
                    || (request.getNativeAbis() != null && !request.getNativeAbis().isEmpty());
            if (!hasNative) {
                return context.decide(CheckReason.VERIFIED);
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
                return context.decide(hasArm64 ? CheckReason.VERIFIED : CheckReason.VIOLATION);
            }
            if (cond.path("warn16KbAlignmentWhenNativeLibsPresent").asBoolean(false)) {
                return context.decide(CheckReason.REVIEW);
            }
            return context.decide(CheckReason.EXECUTION);
        }
    },

    SECRET_LEAK_CHECK(ComplianceEngineConstant.EVAL_SECRET_LEAK_CHECK) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            JsonNode cond = context.rule().getCondition();
            ScanFacts request = context.facts();
            List<String> matched = filterByKeywords(request.getDetectedSecretTypes(), cond.path("includeKeywords"));
            if (matched.isEmpty()) {
                return context.verifyCompleteness(request.getDetectedSecretTypes() != null);
            }
            Map<String, String> params = new HashMap<>();
            params.put("secretList", String.join(", ", matched));
            return context.violation(params);
        }
    },

    EXPORTED_COMPONENT_CHECK(ComplianceEngineConstant.EVAL_EXPORTED_COMPONENT_CHECK) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            ScanFacts request = context.facts();
            List<String> components = request.getUnprotectedExportedComponents();
            if (components == null || components.isEmpty()) {
                return context.verifyCompleteness(request.getUnprotectedExportedComponents() != null);
            }
            List<String> preview = components.size() > 8 ? components.subList(0, 8) : components;
            Map<String, String> params = new HashMap<>();
            params.put("exportedCount", String.valueOf(components.size()));
            params.put("exportedComponents", String.join(", ", preview));
            return context.violation(params);
        }
    },

    DEBUG_SIGN_DEV_ENDPOINT(ComplianceEngineConstant.EVAL_DEBUG_SIGN_DEV_ENDPOINT) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            ScanFacts request = context.facts();
            List<String> issues = new ArrayList<>();
            if (Boolean.TRUE.equals(request.getDebugSigned())) {
                issues.add("Android Debug Certificate (CN=Android Debug)");
            }
            if (request.getDevEndpoints() != null && !request.getDevEndpoints().isEmpty()) {
                issues.addAll(request.getDevEndpoints());
            }
            if (issues.isEmpty()) {
                return context.verifyCompleteness(request.getDebugSigned() != null && request.getDevEndpoints() != null);
            }
            Map<String, String> params = new HashMap<>();
            params.put("debugIssues", String.join(", ", issues));
            return context.violation(params);
        }
    },

    ELF_16KB_CHECK(ComplianceEngineConstant.EVAL_ELF_16KB_CHECK) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            ScanFacts request = context.facts();
            List<String> unaligned = request.getUnaligned16KbSoLibs();
            if (unaligned == null || unaligned.isEmpty()) {
                return context.verifyCompleteness(request.getUnaligned16KbSoLibs() != null);
            }
            List<String> preview = unaligned.size() > 8 ? unaligned.subList(0, 8) : unaligned;
            Map<String, String> params = new HashMap<>();
            params.put("unalignedCount", String.valueOf(unaligned.size()));
            params.put("unalignedLibs", String.join(", ", preview));
            return context.violation(params);
        }
    },

    GOOGLE_ASI_VULNERABILITY(ComplianceEngineConstant.EVAL_GOOGLE_ASI_VULNERABILITY) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            JsonNode cond = context.rule().getCondition();
            ScanFacts request = context.facts();
            List<String> matched = filterByKeywords(request.getAsiSecurityFindings(), cond.path("includeKeywords"));
            if (matched.isEmpty()) {
                return context.verifyCompleteness(request.getAsiSecurityFindings() != null);
            }
            Map<String, String> params = new HashMap<>();
            params.put("asiFindings", String.join(", ", matched));
            return context.violation(params);
        }
    },

    PRIVATE_API_CHECK(ComplianceEngineConstant.EVAL_PRIVATE_API_CHECK) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            ScanFacts request = context.facts();
            List<String> symbols = request.getDetectedPrivateApiSymbols();
            if (symbols == null || symbols.isEmpty()) {
                return context.verifyCompleteness(request.getDetectedPrivateApiSymbols() != null);
            }
            Map<String, String> params = new HashMap<>();
            params.put("privateSymbols", String.join(", ", symbols));
            return context.violation(params);
        }
    };

    /** 规则目录使用的显式类型编码。 */
    @Getter
    private final String type;

    private static List<String> matchBinaryHygieneFlags(List<String> flags, String flagCode) {
        List<String> matched = new ArrayList<>();
        if (flags == null || flags.isEmpty()) {
            return matched;
        }
        String prefix = flagCode + ":";
        for (String item : flags) {
            if (item == null || item.isBlank()) {
                continue;
            }
            if (flagCode.equalsIgnoreCase(item.trim())) {
                matched.add(flagCode);
            } else if (item.length() > prefix.length()
                    && item.substring(0, prefix.length()).equalsIgnoreCase(prefix)) {
                matched.add(item.substring(prefix.length()).trim());
            }
        }
        return matched;
    }

    private static List<String> filterByKeywords(List<String> items, JsonNode keywordArray) {
        if (items == null || items.isEmpty()) {
            return Collections.emptyList();
        }
        if (keywordArray == null || !keywordArray.isArray() || keywordArray.isEmpty()) {
            return items;
        }
        List<String> matched = new ArrayList<>();
        for (String item : items) {
            if (item != null && containsAnyKeyword(item.toLowerCase(Locale.ROOT), keywordArray)) {
                matched.add(item);
            }
        }
        return matched;
    }

    private static boolean containsAnyKeyword(String lowerItem, JsonNode keywordArray) {
        for (JsonNode kw : keywordArray) {
            String token = kw.asText().toLowerCase(Locale.ROOT);
            if (!token.isEmpty() && lowerItem.contains(token)) {
                return true;
            }
        }
        return false;
    }
}
