package org.etd.compliance.engine.constant;

import com.fasterxml.jackson.annotation.JsonValue;
import lombok.RequiredArgsConstructor;

/** 可信程度按采集方式和完整性推导，不接受客户端自行评级。 */
@RequiredArgsConstructor
public enum EvidenceConfidence {
    /** 直接采集。 */
    OBSERVED("OBSERVED"),
    /** 用户声明。 */
    DECLARED("DECLARED"),
    /** 依据有限。 */
    LIMITED("LIMITED");

    private final String code;

    @JsonValue
    public String getCode() {
        return code;
    }
}
