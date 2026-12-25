package org.etd.compliance.engine.model;

import java.time.Instant;

/** 单个来源的巡检结果。异常与并发冲突均不能推进基线。
 * @param sourceCode 来源编码
 * @param platform 来源平台
 * @param sourceUrl 登记地址
 * @param httpStatus HTTP 状态
 * @param changed 是否成功保存差异
 * @param baselineInitialized 是否首次建立基线
 * @param previousHash 旧摘要
 * @param currentHash 本次有效摘要
 * @param checkedAt 巡检时间
 * @param errorMessage 失败说明
 */
public record PolicyCheck(String sourceCode, String platform, String sourceUrl, int httpStatus,
        boolean changed, boolean baselineInitialized, String previousHash, String currentHash,
        Instant checkedAt, String errorMessage) {
}
