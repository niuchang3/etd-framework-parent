package org.etd.compliance.engine.constant;

import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 采集异常原因。使用显式协议编码，禁止由文件名、版本前缀或异常文本推断。 */
@Getter
@RequiredArgsConstructor
public enum CollectionIssue {
    /** 缺少所需文件或字段。 */
    MISSING_INPUT("MISSING_INPUT", CollectionStatus.NOT_COLLECTED),
    /** 仅覆盖部分范围。 */
    LIMITED_SCOPE("LIMITED_SCOPE", CollectionStatus.PARTIAL),
    /** 文件或字段解析失败。 */
    PARSE_FAILED("PARSE_FAILED", CollectionStatus.COLLECTION_FAILED),
    /** 在线探测失败。 */
    PROBE_FAILED("PROBE_FAILED", CollectionStatus.COLLECTION_FAILED),
    /** 在线结果不完整。 */
    INCOMPLETE_RESPONSE("INCOMPLETE_RESPONSE", CollectionStatus.PARTIAL),
    /** 未取得在线数据。 */
    NO_RESULT("NO_RESULT", CollectionStatus.NOT_COLLECTED);

    @JsonValue
    private final String code;
    private final CollectionStatus status;
}
