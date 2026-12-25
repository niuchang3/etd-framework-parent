package org.etd.compliance.engine.model;

import java.util.List;

/**
 * 与数据库生效版本的逐项差异。大整数标识保留在原始 JSON 文本内。
 * @param baseline 对照版本
 * @param target 目标版本
 * @param ruleCount 实际封存的规则数
 * @param sdkCount 实际封存的 SDK 数
 * @param trademarkCount 商标数量
 * @param checkpointCount 检查点数量
 * @param differences 新增、变更、移除条目
 * @param validation 按当前执行器预检的结果
 */
public record ReleaseComparison(String baseline, String target, int ruleCount, int sdkCount, int trademarkCount,
        int checkpointCount, List<Difference> differences, RuleValidationResult validation) {

    /**
     * @param section 所属目录
     * @param code 业务标识
     * @param before 变更前 JSON，新增时为空
     * @param after 变更后 JSON，移除时为空
     */
    public record Difference(String section, String code, String before, String after) {
    }
}
