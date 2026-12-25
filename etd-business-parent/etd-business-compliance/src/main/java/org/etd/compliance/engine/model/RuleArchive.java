package org.etd.compliance.engine.model;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import org.etd.compliance.engine.entity.CompliancePolicyCheckpointEntity;
import org.etd.compliance.engine.entity.CompliancePolicyCheckpointRuleEntity;
import org.etd.compliance.engine.entity.CompliancePolicyClauseEntity;
import org.etd.compliance.engine.entity.CompliancePolicyRequirementEntity;
import org.etd.compliance.engine.entity.CompliancePolicySourceEntity;
import org.etd.compliance.engine.entity.ComplianceRuleCategoryEntity;
import org.etd.compliance.engine.entity.ComplianceRuleDefinitionEntity;
import org.etd.compliance.engine.entity.ComplianceRuleI18nEntity;
import org.etd.compliance.engine.entity.ComplianceTrademarkCatalogEntity;

/**
 * PostgreSQL 发布视图的固定字段白名单。保留原始条件 JSON，由现有加载器严格解析。
 * @param executorVersion 执行器和证据契约版本
 * @param appleLists 独立核对的 Apple 指定 SDK 清单
 * @param sdks 按执行器版本解析的模块档案原文
 * @param categories 冻结的分类列表
 * @param rules 冻结的规则列表
 * @param texts 冻结的文案列表
 * @param trademarks 冻结的商标列表
 * @param sources 冻结的官方来源列表
 * @param clauses 冻结的条款列表
 * @param requirements 冻结的义务列表
 * @param checkpoints 冻结的检查点列表
 * @param links 冻结的检查点关联列表
 */
public record RuleArchive(String executorVersion,
        List<AppleSdkList> appleLists,
        List<JsonNode> sdks,
        List<ComplianceRuleCategoryEntity> categories,
        List<ComplianceRuleDefinitionEntity> rules,
        List<ComplianceRuleI18nEntity> texts,
        List<ComplianceTrademarkCatalogEntity> trademarks,
        List<CompliancePolicySourceEntity> sources,
        List<CompliancePolicyClauseEntity> clauses,
        List<CompliancePolicyRequirementEntity> requirements,
        List<CompliancePolicyCheckpointEntity> checkpoints,
        List<CompliancePolicyCheckpointRuleEntity> links) {
}
