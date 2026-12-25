package org.etd.compliance.engine.core;

import com.fasterxml.jackson.databind.JsonNode;
import org.etd.compliance.engine.constant.RuleConditionField;
import org.etd.compliance.engine.model.SdkCatalogModel;

/** 知识库和政策影响分析共用的显式 SDK 及类别条件引用判断。 */
public final class SdkRuleReference {
    private SdkRuleReference() {
    }

    /** 仅匹配结构化条件值，禁止通过描述和规则名猜测。 */
    public static boolean referencesModule(JsonNode condition, SdkCatalogModel module) {
        for (RuleConditionField field : RuleConditionField.values()) {
            JsonNode value = condition.get(field.getCode());
            if (value == null) {
                continue;
            }
            String expected = switch (field.getKind()) {
                case SDK, SDK_LIST -> module.getSdkCode();
                case CATEGORY, CATEGORY_LIST -> module.getSdkCategory();
                default -> null;
            };
            if (expected == null) {
                continue;
            }
            if (expected.equals(value.textValue())) {
                return true;
            }
            for (JsonNode item : value) {
                if (expected.equals(item.textValue())) {
                    return true;
                }
            }
        }
        return false;
    }
}
