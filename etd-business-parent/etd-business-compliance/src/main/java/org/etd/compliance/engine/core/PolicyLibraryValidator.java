package org.etd.compliance.engine.core;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.model.PolicyLibrary;
import org.etd.compliance.engine.model.RuleDefinitionModel;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.model.RuleValidationResult;

/** 校验政策依据链的结构一致性。原文语义和证据充分性仍由人工确认。 */
final class PolicyLibraryValidator {

    private PolicyLibraryValidator() {
    }

    /** 关联链断裂时拒绝本次快照，未绑定规则的人工检查点仍可发布。 */
    static void validate(RuleEngineSnapshot snapshot, RuleValidationResult result) {
        PolicyLibrary library = snapshot.getPolicies();
        if (library.checkpointList().isEmpty()) {
            result.reject("catalog", "policy.checkpoints", "官方政策库缺少启用的检查点");
        }
        Set<String> sources = new HashSet<>();
        for (PolicyLibrary.Source source : library.sourceList()) {
            if (missing(source.sourceCode(), source.sourceName(), source.platform()) || !sources.add(source.sourceCode())
                    || !Boolean.TRUE.equals(source.official()) || !RuleTextValidator.isOfficialLink(source.sourceUrl())) {
                result.reject(source.sourceCode(), "policy.source", "请检查官方来源编码、名称、机构和 HTTPS 地址");
            }
        }
        Set<String> clauses = new HashSet<>();
        for (PolicyLibrary.Clause clause : library.clauseList()) {
            if (missing(clause.clauseCode(), clause.title(), clause.locator()) || !clauses.add(clause.clauseCode())
                    || !sources.contains(clause.sourceCode()) || clause.verifiedAt() == null
                    || clause.verifiedAt().isAfter(snapshot.getLoadedAt())) {
                result.reject(clause.clauseCode(), "policy.clause", "请检查条款编码、原文位置、核对时间及启用的官方来源");
            }
        }
        Map<String, PolicyLibrary.Requirement> requirements = validateRequirements(library, clauses, result);
        Map<String, PolicyLibrary.Checkpoint> points = validateCheckpoints(library, requirements, result);
        validateLinks(snapshot, requirements, points, result);
    }

    private static Map<String, PolicyLibrary.Requirement> validateRequirements(PolicyLibrary library,
            Set<String> clauses, RuleValidationResult result) {
        Map<String, PolicyLibrary.Requirement> requirements = new HashMap<>();
        Set<String> unused = new HashSet<>(clauses);
        for (PolicyLibrary.Requirement item : library.requirementList()) {
            String code = item.requirementCode();
            unused.remove(item.clauseCode());
            if (missing(code, item.appType(), item.appliesWhen(), item.obligation(), item.exemptions(),
                    item.marketCode(), item.platform()) || requirements.putIfAbsent(code, item) != null
                    || !clauses.contains(item.clauseCode()) || !RuleConditionValidator.MARKETS.contains(item.marketCode())
                    || !RuleConfigurationValidator.PLATFORMS.contains(item.platform())) {
                result.reject(code, "policy.requirement", "请检查义务编码、条款、适用范围、义务和例外");
            }
            if (item.effectiveOn() != null && (item.endsOn() != null && item.endsOn().isBefore(item.effectiveOn())
                    || item.extensionUntil() != null && item.extensionUntil().isBefore(item.effectiveOn()))) {
                result.reject(code, "policy.effectiveOn", "终止日和延期截止日不得早于生效日");
            }
        }
        for (String code : unused) {
            result.reject(code, "policy.clause", "条款缺少启用的具体义务");
        }
        return requirements;
    }

    private static Map<String, PolicyLibrary.Checkpoint> validateCheckpoints(PolicyLibrary library,
            Map<String, PolicyLibrary.Requirement> requirements, RuleValidationResult result) {
        Map<String, PolicyLibrary.Checkpoint> points = new HashMap<>();
        Set<String> unused = new HashSet<>(requirements.keySet());
        for (PolicyLibrary.Checkpoint point : library.checkpointList()) {
            String code = point.checkpointCode();
            unused.remove(point.requirementCode());
            if (missing(code, point.question(), point.evidenceNeeded(), point.reviewBoundary())
                    || points.putIfAbsent(code, point) != null || !requirements.containsKey(point.requirementCode())) {
                result.reject(code, "policy.checkpoint", "检查点须有唯一编码、有效义务、问题、所需证据及人工复核边界");
            }
        }
        for (String code : unused) {
            result.reject(code, "policy.requirement", "义务缺少启用的检查点");
        }
        return points;
    }

    private static void validateLinks(RuleEngineSnapshot snapshot, Map<String, PolicyLibrary.Requirement> requirements,
            Map<String, PolicyLibrary.Checkpoint> points, RuleValidationResult result) {
        Map<String, RuleDefinitionModel> rules = new HashMap<>();
        for (RuleDefinitionModel rule : snapshot.getRules()) {
            rules.put(rule.getRuleCode(), rule);
        }
        Set<PolicyLibrary.CheckpointRule> seen = new HashSet<>();
        for (PolicyLibrary.CheckpointRule link : snapshot.getPolicies().checkpointRuleList()) {
            PolicyLibrary.Checkpoint point = points.get(link.checkpointCode());
            RuleDefinitionModel rule = rules.get(link.ruleCode());
            if (point == null || rule == null || !seen.add(link)) {
                result.reject(link.ruleCode(), "policy.checkpointRule", "检查点或规则未启用，或重复关联 " + link.checkpointCode());
                continue;
            }
            PolicyLibrary.Requirement item = requirements.get(point.requirementCode());
            if (item == null || !overlaps(item, rule)) {
                result.reject(link.ruleCode(), "policy.scope", "关联义务无效，或平台、市场无交集 " + link.checkpointCode());
            }
        }
    }

    private static boolean overlaps(PolicyLibrary.Requirement item, RuleDefinitionModel rule) {
        String both = ComplianceEngineConstant.PLATFORM_BOTH;
        String global = ComplianceEngineConstant.MARKET_GLOBAL;
        boolean samePlatform = both.equals(item.platform()) || both.equals(rule.getPlatform())
                || item.platform().equals(rule.getPlatform());
        return samePlatform && rule.getTargetMarkets() != null && (global.equals(item.marketCode())
                || rule.getTargetMarkets().contains(global) || rule.getTargetMarkets().contains(item.marketCode()));
    }

    private static boolean missing(String... values) {
        for (String value : values) {
            if (value == null || value.isBlank()) {
                return true;
            }
        }
        return false;
    }
}
