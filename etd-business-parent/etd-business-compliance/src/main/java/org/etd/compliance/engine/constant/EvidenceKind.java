package org.etd.compliance.engine.constant;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;

/** 服务端对输入值执行严格类型检查，禁止字符串转布尔值或空值转零。 */
public enum EvidenceKind {
    FLAG, INTEGER, SIZE, TEXT, STRINGS, KEYS, ONLINE;

    private static final int MAX_ITEMS = 4096;
    private static final int MAX_KEY_LENGTH = 512;
    private static final int MAX_TEXT_LENGTH = 65536;

    /** 检查单项证据的结构及大小。显式空数组和空对象允许参与判断。 */
    public boolean accepts(JsonNode value) {
        if (value == null || value.isNull()) {
            return false;
        }
        return switch (this) {
            case FLAG -> value.isBoolean();
            case INTEGER -> value.isIntegralNumber() && value.canConvertToInt() && value.intValue() > 0;
            case SIZE -> value.isIntegralNumber() && value.canConvertToLong() && value.longValue() > 0;
            case TEXT -> value.isTextual() && !value.asText().isBlank() && value.asText().length() <= MAX_TEXT_LENGTH;
            case STRINGS -> value.isArray() && validItems(value);
            case KEYS -> value.isObject() && validItems(value);
            case ONLINE -> false;
        };
    }

    private boolean validItems(JsonNode value) {
        if (value.size() > MAX_ITEMS) {
            return false;
        }
        if (value.isObject()) {
            for (Map.Entry<String, JsonNode> entry : value.properties()) {
                String key = entry.getKey();
                if (key.isBlank() || key.length() > MAX_KEY_LENGTH) {
                    return false;
                }
            }
        }
        for (JsonNode item : value) {
            if (!item.isTextual() || item.asText().length() > MAX_TEXT_LENGTH
                    || value.isArray() && item.asText().isBlank()) {
                return false;
            }
        }
        return true;
    }
}
