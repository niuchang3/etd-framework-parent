package org.etd.compliance.engine.model;

import java.util.List;

/** 封存巡检时的候选影响。定位只做提示，未能定位的条款仍保留。
 * @param linked 生效目录中是否存在同编码同地址的官方来源
 * @param locatedClauseCodes 差异中匹配编号的优先复核条款
 * @param clauses 文件下全部条款
 * @param requirements 已核实的适用性和日期
 * @param checkpoints 全部检查点，包括纯人工问题
 * @param links 显式检查点规则关系
 * @param sourceSdkCodes 使用该官方文档的 SDK 模块
 * @param sdkRuleCodes 显式引用这些模块或类别的规则
 * @param ruleSdkCodes 条款关联规则显式引用的模块
 * @param dates 新正文变化部分出现的日期线索
 * @param scope 新正文变化部分出现的适用条件线索
 */
public record PolicyImpact(boolean linked, List<String> locatedClauseCodes, List<PolicyLibrary.Clause> clauses,
        List<PolicyLibrary.Requirement> requirements, List<PolicyLibrary.Checkpoint> checkpoints,
        List<PolicyLibrary.CheckpointRule> links, List<String> sourceSdkCodes, List<String> sdkRuleCodes,
        List<String> ruleSdkCodes, List<String> dates, List<String> scope) {
}
