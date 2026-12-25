package org.etd.compliance.engine.model;

import java.time.Instant;

/**
 * 发布状态申请，禁止客户端直接指定执行器、快照内容、审核人和生效时间。
 * @param revision 目标修订序号
 * @param activeVersion 审核时的生效版本
 * @param activeRevision 生效版本修订序号
 * @param targetStatus 期望状态
 * @param verificationRef 核实和测试依据
 * @param scheduledAt 计划生效时间
 */
public record ReleaseTransition(int revision, String activeVersion, int activeRevision,
        String targetStatus, String verificationRef, Instant scheduledAt) {
}
