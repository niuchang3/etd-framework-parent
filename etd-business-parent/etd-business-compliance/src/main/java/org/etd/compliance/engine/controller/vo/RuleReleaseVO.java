package org.etd.compliance.engine.controller.vo;

import java.time.Instant;

/**
 * 只返回发布元数据，不下发整份封存或数据库审计字段。
 * @param releaseVersion 唯一版本
 * @param revision 乐观锁序号
 * @param releaseStatus 发布状态
 * @param changeSummary 变更说明
 * @param executorVersion 执行器版本
 * @param snapshotHash 冻结的内容摘要
 * @param verificationRef 核实及回归记录
 * @param createTime 创建时间
 * @param scheduledAt 排期时间
 * @param publishedAt 最近一次生效时间
 */
public record RuleReleaseVO(String releaseVersion, int revision, String releaseStatus,
        String changeSummary, String executorVersion, String snapshotHash, String verificationRef,
        Instant createTime, Instant scheduledAt, Instant publishedAt) {
}
