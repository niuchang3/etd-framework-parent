package org.etd.compliance.engine.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** 随规则一起加载的政策目录。关联按稳定编码表达，保留没有自动规则的人工检查点。
 * @param sourceList 政策出处列表
 * @param clauseList 官方文件条款列表
 * @param requirementList 政策义务及适用范围列表
 * @param checkpointList 政策检查点列表
 * @param checkpointRuleList 检查点与规则的关联列表
 */
public record PolicyLibrary(
        List<Source> sourceList,
        List<Clause> clauseList,
        List<Requirement> requirementList,
        List<Checkpoint> checkpointList,
        List<CheckpointRule> checkpointRuleList) {

    /** 冻结各层数据，避免外部列表更新影响已装载的目录。 */
    public PolicyLibrary {
        sourceList = List.copyOf(sourceList);
        clauseList = List.copyOf(clauseList);
        requirementList = List.copyOf(requirementList);
        checkpointList = List.copyOf(checkpointList);
        checkpointRuleList = List.copyOf(checkpointRuleList);
    }

    /** 政策出处。
     * @param sourceCode 来源唯一编码
     * @param sourceName 来源文件或页面名称
     * @param platform 发布机构编码
     * @param sourceUrl 官方原文地址
     * @param official 是否为官方一手来源
     */
    public record Source(
            String sourceCode,
            String sourceName,
            String platform,
            String sourceUrl,
            Boolean official) {
    }

    /** 官方文件条款。
     * @param clauseCode 条款唯一编码
     * @param sourceCode 原文来源编码
     * @param locator 原文条款编号或小节位置
     * @param title 条款中文主题
     * @param verifiedAt 对照官方原文的时间，独立于巡检时间和人工审批
     */
    public record Clause(
            String clauseCode,
            String sourceCode,
            String locator,
            String title,
            Instant verifiedAt) {
    }

    /** 政策义务及适用范围。
     * @param requirementCode 义务唯一编码
     * @param clauseCode 所属条款编码
     * @param platform 适用平台 ios、android 或 both
     * @param marketCode 适用市场编码，GLOBAL 表示不限地区
     * @param appType 适用应用类型或主体
     * @param appliesWhen 具体触发条件
     * @param obligation 需要履行的具体义务
     * @param exemptions 已核实的例外或复核边界
     * @param effectiveOn 官方生效日，未明确时留空
     * @param endsOn 官方终止日，未明确时留空
     * @param extensionUntil 获批延期截止日，不代表默认延期
     * @param nextChange 已公布的下一阶段变化，未取得时留空
     */
    public record Requirement(
            String requirementCode,
            String clauseCode,
            String platform,
            String marketCode,
            String appType,
            String appliesWhen,
            String obligation,
            String exemptions,
            LocalDate effectiveOn,
            LocalDate endsOn,
            LocalDate extensionUntil,
            String nextChange) {
    }

    /** 政策检查点。
     * @param checkpointCode 检查点唯一编码
     * @param requirementCode 所属政策义务编码
     * @param question 单个可独立核实的问题
     * @param evidenceNeeded 验证所需证据，不代表已经取得
     * @param reviewBoundary 必须人工复核的范围或判断限制
     */
    public record Checkpoint(
            String checkpointCode,
            String requirementCode,
            String question,
            String evidenceNeeded,
            String reviewBoundary) {
    }

    /** 检查点与规则的关联。
     * @param checkpointCode 所关联的检查点编码
     * @param ruleCode 规则目录的稳定编码
     */
    public record CheckpointRule(
            String checkpointCode,
            String ruleCode) {
    }
}
