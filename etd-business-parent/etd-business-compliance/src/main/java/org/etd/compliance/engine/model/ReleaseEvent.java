package org.etd.compliance.engine.model;

import java.time.Instant;

/**
 * 规则版本变更事件。
 * @param eventId 顺序号
 * @param releaseVersion 发布名称
 * @param previousStatus 初始状态，首次为空
 * @param releaseStatus 变更后状态
 * @param operatorId 操作人，系统执行为空
 * @param occurredAt 操作时间
 */
public record ReleaseEvent(String eventId, String releaseVersion, String previousStatus,
        String releaseStatus, String operatorId, Instant occurredAt) {
}
