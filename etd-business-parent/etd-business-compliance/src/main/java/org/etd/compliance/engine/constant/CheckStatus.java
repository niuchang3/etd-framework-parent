package org.etd.compliance.engine.constant;

import com.fasterxml.jackson.annotation.JsonValue;
import lombok.RequiredArgsConstructor;

/** 单条规则的唯一检测结论。风险等级仅对未通过项生效。 */
@RequiredArgsConstructor
public enum CheckStatus {
    PASSED("PASSED"),
    FAILED("FAILED"),
    UNKNOWN("UNKNOWN"),
    NOT_APPLICABLE("NOT_APPLICABLE"),
    MANUAL_REVIEW("MANUAL_REVIEW"),
    ERROR("ERROR");

    private final String code;

    @JsonValue
    public String getCode() {
        return code;
    }
}
