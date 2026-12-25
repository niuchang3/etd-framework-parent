package org.etd.compliance.engine.model;

import java.time.Instant;

/** 变更列表投影，辅助线索不允许进入审核流程。
 * @param id 存档序号
 * @param sourceCode 来源编码
 * @param sourceName 来源名称
 * @param official 是否官方
 * @param sourceUrl 授权原址
 * @param resolvedUrl 实际访问地址
 * @param observedAt 采集时间
 * @param contentHash 正文摘要
 * @param releaseVersion 巡检所用发布版本
 * @param snapshotHash 发布快照摘要
 * @param reviewStatus 复核状态，基线和辅助线索为空
 * @param reviewedAt 复核时间
 * @param reviewedBy 复核人
 * @param reviewNote 复核依据
 * @param resolvedAt 结案时间
 * @param resolvedBy 结案人
 * @param resolutionNote 验证依据
 * @param resolvedVersion 结案时生效的发布版本
 */
public record PolicyChange(
        Long id,
        String sourceCode,
        String sourceName,
        boolean official,
        String sourceUrl,
        String resolvedUrl,
        Instant observedAt,
        String contentHash,
        String releaseVersion,
        String snapshotHash,
        String reviewStatus,
        Instant reviewedAt,
        Long reviewedBy,
        String reviewNote,
        Instant resolvedAt,
        Long resolvedBy,
        String resolutionNote,
        String resolvedVersion) {
}
