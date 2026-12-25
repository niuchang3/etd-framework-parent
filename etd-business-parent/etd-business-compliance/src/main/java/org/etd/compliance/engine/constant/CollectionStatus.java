package org.etd.compliance.engine.constant;

import com.fasterxml.jackson.annotation.JsonValue;
import lombok.RequiredArgsConstructor;

/** 单个字段的采集状态，冲突由服务端归并后判定。 */
@RequiredArgsConstructor
public enum CollectionStatus {
    /** 已完整采集。 */
    COMPLETE("COMPLETE"),
    /** 部分采集。 */
    PARTIAL("PARTIAL"),
    /** 未采集。 */
    NOT_COLLECTED("NOT_COLLECTED"),
    /** 采集失败。 */
    COLLECTION_FAILED("COLLECTION_FAILED"),
    /** 证据冲突。 */
    CONFLICT("CONFLICT");

    private final String code;

    @JsonValue
    public String getCode() {
        return code;
    }
}
