package org.etd.compliance.engine.constant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 官方文件变化的人工处置阶段，独立于扫描结果与发布状态。 */
@Getter
@RequiredArgsConstructor
public enum PolicyReviewStatus {
    /** 已发现正文变化。 */
    PENDING("PENDING"),
    /** 已确认影响，等待修订和发布。 */
    CONFIRMED("CONFIRMED"),
    /** 已人工确认无需修订。 */
    DISMISSED("DISMISSED"),
    /** 已人工验证并关联新发布。 */
    RESOLVED("RESOLVED");

    private final String code;
}
