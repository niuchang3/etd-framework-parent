package org.etd.compliance.engine.model;

import java.time.Instant;

/** 每次有效正文变化只保存一份存档。
 * @param id 存档序号
 * @param sourceCode 来源编码
 * @param sourceName 来源名称
 * @param official 是否官方
 * @param sourceUrl 授权原址
 * @param resolvedUrl 实际访问地址
 * @param observedAt 采集时间
 * @param previousId 前一份存档序号
 * @param contentHash 正文摘要
 * @param contentText 规范化正文
 * @param releaseVersion 巡检所用发布版本
 * @param snapshotHash 发布快照摘要
 * @param impactJson 冻结影响清单
 * @param reviewStatus 复核状态，基线和辅助线索为空
 */
public record PolicyObservation(
        Long id,
        String sourceCode,
        String sourceName,
        boolean official,
        String sourceUrl,
        String resolvedUrl,
        Instant observedAt,
        Long previousId,
        String contentHash,
        String contentText,
        String releaseVersion,
        String snapshotHash,
        String impactJson,
        String reviewStatus) {
}
