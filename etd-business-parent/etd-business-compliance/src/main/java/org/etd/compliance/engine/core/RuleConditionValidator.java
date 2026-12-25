package org.etd.compliance.engine.core;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.constant.EvidenceCode;
import org.etd.compliance.engine.constant.EvidenceKind;
import org.etd.compliance.engine.constant.RuleConditionField;
import org.etd.compliance.engine.constant.RuleConditionProfile;
import org.etd.compliance.engine.evaluator.RuleConditions;
import org.etd.compliance.engine.model.RuleDefinitionModel;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.model.RuleValidationResult;
import org.etd.compliance.engine.model.ScanFacts;
import org.etd.compliance.engine.model.SdkCatalogModel;

/** 严格按运行分支核对字段集合、JSON 原始类型、值域及引用，拒绝未被执行的多余条件。 */
final class RuleConditionValidator {

    /** 当前管理端问卷可选的发行市场。 */
    static final Set<String> MARKETS = Set.of(ComplianceEngineConstant.MARKET_GLOBAL, "US", "EEA", "UK",
            "CH", "CA", "AU", "JP", "KR", "BR", "SG", "TH", "IN", "SA", "AE");
    private static final Set<String> GOODS = Set.of(ComplianceEngineConstant.GOODS_DIGITAL,
            ComplianceEngineConstant.GOODS_PHYSICAL, "NONE");
    private static final Set<String> VERTICALS = Set.of("FINANCE_CRYPTO", "HEALTH", "LOOT_BOX");
    /** 当前版本比较器按数值分段解析。 */
    private static final Pattern VERSION = Pattern.compile("[0-9]{1,9}(?:\\.[0-9]{1,9})*");
    /** 该评估器只读取 16 KB 对齐的采集结果，其他阈值无法执行。 */
    private static final int ALIGNMENT_BYTES = 16 * 1024;

    private RuleConditionValidator() {
    }

    /** 仅接受一个完整分支。未匹配时返回空并写入阻断错误。 */
    static RuleConditionProfile match(RuleDefinitionModel rule, RuleValidationResult result) {
        JsonNode condition = rule.getCondition();
        if (condition == null || !condition.isObject()) {
            result.reject(rule.getRuleCode(), "condition", "条件必须为 JSON 对象");
            return null;
        }
        Set<String> keys = new LinkedHashSet<>();
        condition.fieldNames().forEachRemaining(keys::add);
        List<RuleConditionProfile> candidates = new ArrayList<>();
        for (RuleConditionProfile profile : RuleConditionProfile.values()) {
            if (profile.getType().equals(rule.getEvaluatorType())) {
                if (profile.getKeys().equals(keys)) {
                    return profile;
                }
                candidates.add(profile);
            }
        }
        rejectCombination(rule, keys, candidates, result);
        return null;
    }

    private static void rejectCombination(RuleDefinitionModel rule, Set<String> keys,
            List<RuleConditionProfile> candidates, RuleValidationResult result) {
        Set<String> unknown = new HashSet<>(keys);
        for (RuleConditionProfile candidate : candidates) {
            unknown.removeAll(candidate.getKeys());
        }
        if (!unknown.isEmpty()) {
            for (String field : unknown) {
                result.reject(rule.getRuleCode(), "condition." + field, "该评估器不支持此字段");
            }
            return;
        }
        for (RuleConditionProfile candidate : candidates) {
            if (candidate.getKeys().containsAll(keys)) {
                Set<String> missing = new HashSet<>(candidate.getKeys());
                missing.removeAll(keys);
                result.reject(rule.getRuleCode(), "condition", "缺少完整条件，当前分支还需要 " + missing);
                return;
            }
        }
        result.reject(rule.getRuleCode(), "condition", "评估器 " + rule.getEvaluatorType() + " 不支持字段组合 " + keys);
    }

    static void validate(RuleDefinitionModel rule, RuleConditionProfile profile, RuleEngineSnapshot snapshot,
            RuleValidationResult result) {
        if (!ComplianceEngineConstant.PLATFORM_BOTH.equals(profile.getPlatform())
                && !profile.getPlatform().equals(rule.getPlatform())) {
            result.reject(rule.getRuleCode(), "platform", "该条件只支持 " + profile.getPlatform());
        }
        for (RuleConditionField field : profile.getFields()) {
            JsonNode value = rule.getCondition().get(field.getCode());
            if (!validValue(field, value, snapshot, rule)) {
                result.reject(rule.getRuleCode(), "condition." + field.getCode(), describeProblem(field));
            }
        }
        RuleReachability.validate(rule, profile, snapshot, result);
    }

    private static String describeProblem(RuleConditionField field) {
        return switch (field.getKind()) {
            case FLAG -> "必须引用引擎可读取的布尔证据字段";
            case SDK, SDK_LIST -> "必须引用已启用的 SDK 编码，列表不可为空或重复";
            case CATEGORY, CATEGORY_LIST -> "必须引用 SDK 目录中存在的分类，列表不可为空或重复";
            case TEXT_LIST -> "必须是非空字符串列表，元素不得为空";
            case ENABLED -> "当前执行分支要求布尔值 true";
            case BOOLEAN -> "必须是布尔值";
            case RATE -> "必须是 0 到 1 之间的数值";
            case VERSION -> "必须是有效的数字版本";
            case ALIGNMENT -> "当前采集器只支持 16384 字节";
            case NON_NEGATIVE -> "必须是非负整数";
            case POSITIVE -> "必须是正整数";
            case TEXT -> "字段必须是该条件支持的非空字符串";
        };
    }

    private static boolean validValue(RuleConditionField field, JsonNode value, RuleEngineSnapshot snapshot,
            RuleDefinitionModel rule) {
        if (value == null || value.isNull()) {
            return false;
        }
        return switch (field.getKind()) {
            case ENABLED -> value.isBoolean() && value.booleanValue();
            case BOOLEAN -> value.isBoolean();
            case RATE -> value.isNumber() && value.doubleValue() >= 0 && value.doubleValue() <= 1;
            case POSITIVE -> value.isIntegralNumber() && value.canConvertToInt() && value.intValue() > 0;
            case NON_NEGATIVE -> value.isIntegralNumber() && value.canConvertToInt() && value.intValue() >= 0;
            case ALIGNMENT -> value.isIntegralNumber() && value.canConvertToInt() && value.intValue() == ALIGNMENT_BYTES;
            case VERSION -> value.isTextual() && validVersion(value.textValue()) && value.textValue().split("\\.").length <= 2;
            case FLAG -> validText(value) && validFlag(value.textValue(), field);
            case SDK -> validText(value) && snapshot.getSdkByCode().containsKey(value.textValue());
            case CATEGORY -> validText(value) && hasCategory(snapshot, value.textValue());
            case TEXT_LIST, SDK_LIST, CATEGORY_LIST -> validList(value, field, snapshot);
            case TEXT -> validText(value) && validChoice(field, value.textValue(), rule);
        };
    }

    private static boolean validText(JsonNode node) {
        return node.isTextual() && !node.textValue().isBlank() && node.textValue().equals(node.textValue().strip());
    }

    private static boolean validList(JsonNode array, RuleConditionField field, RuleEngineSnapshot snapshot) {
        if (!array.isArray() || array.isEmpty()) {
            return false;
        }
        Set<String> seen = new HashSet<>();
        for (JsonNode node : array) {
            if (!validText(node)) {
                return false;
            }
            String text = node.textValue();
            if (!seen.add(text) && (field.getKind() != RuleConditionField.Kind.TEXT_LIST
                    || field == RuleConditionField.UNLESS_FLAG_MARKETS)) {
                return false;
            }
            if (field.getKind() == RuleConditionField.Kind.SDK_LIST && !snapshot.getSdkByCode().containsKey(text)
                    || field.getKind() == RuleConditionField.Kind.CATEGORY_LIST && !hasCategory(snapshot, text)) {
                return false;
            }
            if (field == RuleConditionField.UNLESS_FLAG_MARKETS
                    && (!MARKETS.contains(text) || ComplianceEngineConstant.MARKET_GLOBAL.equals(text))) {
                return false;
            }
        }
        return true;
    }

    private static boolean validChoice(RuleConditionField field, String text, RuleDefinitionModel rule) {
        return switch (field) {
            case CHECK_FIELD -> ComplianceEngineConstant.EVAL_SCHEME_CHECK.equals(rule.getEvaluatorType())
                    ? EvidenceCode.BACKGROUND_MODES.getCode().equals(text) || EvidenceCode.QUERY_SCHEMES.getCode().equals(text)
                    : EvidenceCode.HAS_PRIVACY_MANIFEST.getCode().equals(text);
            case CHECK_TYPE -> ComplianceEngineConstant.PLATFORM_IOS.equals(rule.getPlatform())
                    ? ComplianceEngineConstant.CHECK_APPLE_IAP.equals(text) : ComplianceEngineConstant.CHECK_GOOGLE_VITALS.equals(text);
            case BUSINESS_GOODS_TYPE, ONLY_FOR_GOODS_TYPE -> GOODS.contains(text);
            case WHEN_VERTICAL_CATEGORY -> VERTICALS.contains(text);
            case TARGET_CATEGORY -> RuleReachability.supportsApiCategory(text);
            case FLAG_CODE -> RuleReachability.supportsBinaryFlag(text);
            default -> true;
        };
    }

    /** 使用实际问卷读取逻辑验证，避免仅凭 Java 有同名属性就放行。 */
    private static boolean validFlag(String code, RuleConditionField field) {
        try {
            EvidenceCode evidence = EvidenceCode.fromCode(code);
            if (field == RuleConditionField.FORBIDDEN_TRUE_CONFIG_KEY) {
                return evidence == EvidenceCode.FACEBOOK_AUTO_LOG_APP_EVENTS_ENABLED;
            }
            ScanFacts facts = new ScanFacts();
            RuleConditions.readBooleanFlag(facts, code);
            return evidence.getKind() == EvidenceKind.FLAG;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private static boolean hasCategory(RuleEngineSnapshot snapshot, String category) {
        for (SdkCatalogModel sdk : snapshot.getSdks()) {
            if (category.equals(sdk.getSdkCategory())) {
                return true;
            }
        }
        return false;
    }

    static boolean validMarkets(List<String> values) {
        if (values == null || values.isEmpty() || values.size() > 1 && values.contains(ComplianceEngineConstant.MARKET_GLOBAL)) {
            return false;
        }
        Set<String> seen = new HashSet<>();
        for (String market : values) {
            if (market == null || !MARKETS.contains(market) || !seen.add(market)) {
                return false;
            }
        }
        return true;
    }

    static boolean validVersion(String value) {
        return value != null && VERSION.matcher(value).matches() && !value.matches("[0.]+");
    }
}
