package org.etd.compliance.engine.constant;

import com.fasterxml.jackson.annotation.JsonValue;
import lombok.RequiredArgsConstructor;

/** 证据来源，在线来源只允许服务端写入。 */
@RequiredArgsConstructor
public enum EvidenceSource {
    /** 安装包。 */
    BINARY("BINARY"),
    /** 工程配置。 */
    PROJECT_CONFIG("PROJECT_CONFIG"),
    /** 用户确认。 */
    QUESTIONNAIRE("QUESTIONNAIRE"),
    /** 网页探测。 */
    WEB_PROBE("WEB_PROBE"),
    /** 商店后台。 */
    STORE_API("STORE_API"),
    /** 公开商店。 */
    PUBLIC_STORE("PUBLIC_STORE");

    private final String code;

    @JsonValue
    public String getCode() {
        return code;
    }
}
