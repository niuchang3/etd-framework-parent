package org.etd.compliance.engine.controller.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import org.etd.compliance.engine.constant.CollectionIssue;
import org.etd.compliance.engine.constant.CollectionStatus;
import org.etd.compliance.engine.constant.EvidenceScope;
import org.etd.compliance.engine.constant.EvidenceCode;
import org.etd.compliance.engine.constant.EvidenceSource;

/**
 * 单个来源的一次观测。禁止携带原始文件、密钥或令牌。
 * @param evidenceCode 证据字段编码
 * @param sourceType 采集来源
 * @param collectionScope 实际采集范围，独立于文件位置和采集器版本
 * @param collectionIssue 非完整观测的结构化原因，禁止提交异常原文
 * @param collectionStatus 采集完成程度，冲突由服务端计算
 * @param value 实际观测值，未采集和失败时必须留空
 * @param sourceLocation 文件相对位置或表单字段位置
 * @param collectedAt 采集时间点
 * @param collectorVersion 采集器版本
 * @param buildIdentifier 证据所属构建标识
 * @param appVersion 证据所属应用版本
 */
public record EvidenceInputDTO(
        @NotNull EvidenceCode evidenceCode,
        @NotNull EvidenceSource sourceType,
        @NotNull EvidenceScope collectionScope,
        CollectionIssue collectionIssue,
        @NotNull CollectionStatus collectionStatus,
        JsonNode value,
        @NotBlank @Size(max = 256) @Pattern(regexp = LOCATION_PATTERN) String sourceLocation,
        @NotNull Instant collectedAt,
        @NotBlank @Pattern(regexp = "[A-Za-z0-9._-]{1,64}") String collectorVersion,
        @NotBlank @Pattern(regexp = BUILD_PATTERN) String buildIdentifier,
        @Size(max = 64) String appVersion) {

    /** 来源及嵌套包内清单位置共用的相对路径约束。 */
    public static final String LOCATION_PATTERN = "(?!/)(?!.*[.][.]/)(?!.*(?:^|/)[.][.]$)[^:?#\\\\\\p{Cntrl}]+";

    /** 仅接受不含路径、查询参数和空白的构建标识。 */
    public static final String BUILD_PATTERN = "[A-Za-z0-9._-]{1,128}";

    /** 采集协议没有扩展透传字段，拒绝自填可信度、异常原文或未声明的请求内容。 */
    @JsonAnySetter
    public void rejectUnknown(String field, Object value) {
        throw new IllegalArgumentException("采集协议中包含未声明的字段");
    }
}
