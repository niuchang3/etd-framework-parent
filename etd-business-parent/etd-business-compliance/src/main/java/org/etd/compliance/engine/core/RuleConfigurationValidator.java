package org.etd.compliance.engine.core;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.constant.RuleConditionProfile;
import org.etd.compliance.engine.model.RuleCategoryModel;
import org.etd.compliance.engine.model.RuleDefinitionModel;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.model.RuleValidationResult;
import org.springframework.stereotype.Component;

/** 针对同一候选快照检查可执行性、目录引用及报告内容，不发起外部探测。 */
@Component
@RequiredArgsConstructor
public final class RuleConfigurationValidator {

    static final Set<String> PLATFORMS = Set.of(ComplianceEngineConstant.PLATFORM_ANDROID,
            ComplianceEngineConstant.PLATFORM_IOS, ComplianceEngineConstant.PLATFORM_BOTH);
    private static final Set<String> SEVERITIES = Set.of(ComplianceEngineConstant.SEVERITY_BLOCKER,
            ComplianceEngineConstant.SEVERITY_WARNING, ComplianceEngineConstant.SEVERITY_INFO);
    private final RuleEvaluatorRegistry registry;

    /**
     * @param snapshot 从同一读事务加载的待生效目录
     * @return 当前候选版本的校验报告，绝不跳过有错的规则再发布
     */
    public RuleValidationResult validate(RuleEngineSnapshot snapshot) {
        RuleValidationResult result = new RuleValidationResult(snapshot.getReleaseVersion(), snapshot.getRules().size());
        Map<String, String> categories = new HashMap<>();
        for (RuleCategoryModel category : snapshot.getCategories()) {
            categories.put(category.getCategoryCode(), category.getPlatformScope());
        }
        SdkCatalogValidator.validate(snapshot, result);
        if (snapshot.getRules().isEmpty()) {
            result.reject("catalog", "rules", "没有可加载的启用规则");
        }
        Set<String> codes = new HashSet<>();
        Map<RuleSignature, String> signatures = new HashMap<>();
        for (RuleDefinitionModel rule : snapshot.getRules()) {
            if (!codes.add(rule.getRuleCode())) {
                result.reject(rule.getRuleCode(), "ruleCode", "规则编号重复");
            }
            validateScope(rule, categories, result);
            validateRule(rule, snapshot, result);
            checkDuplicate(rule, signatures, result);
        }
        RuleReachability.checkOpposingFlags(snapshot.getRules(), result);
        PolicyLibraryValidator.validate(snapshot, result);
        return result;
    }

    private void validateRule(RuleDefinitionModel rule, RuleEngineSnapshot snapshot, RuleValidationResult result) {
        String type = rule.getEvaluatorType();
        if (type == null || !registry.getRegisteredTypes().contains(type)) {
            result.reject(rule.getRuleCode(), "evaluatorType", "未注册可执行的评估器");
            return;
        }
        RuleConditionProfile profile = RuleConditionValidator.match(rule, result);
        if (profile == null) {
            return;
        }
        RuleConditionValidator.validate(rule, profile, snapshot, result);
        RuleTextValidator.validate(rule, profile, snapshot, result);
        if (ComplianceEngineConstant.PLATFORM_BOTH.equals(rule.getPlatform())) {
            validateEvidence(rule, ComplianceEngineConstant.PLATFORM_ANDROID, result);
            validateEvidence(rule, ComplianceEngineConstant.PLATFORM_IOS, result);
        } else {
            validateEvidence(rule, rule.getPlatform(), result);
        }
    }

    private void validateEvidence(RuleDefinitionModel rule, String platform, RuleValidationResult result) {
        try {
            if (RuleEvidence.resolveCodes(rule, platform).isEmpty()) {
                result.reject(rule.getRuleCode(), "evidenceCodes", platform + " 没有声明证据依赖");
            }
        } catch (IllegalArgumentException ex) {
            result.reject(rule.getRuleCode(), "evidenceCodes", platform + " 引用的证据字段未注册");
        }
    }

    private void validateScope(RuleDefinitionModel rule, Map<String, String> categories, RuleValidationResult result) {
        String code = rule.getRuleCode();
        String platform = rule.getPlatform();
        String scope = categories.get(rule.getPillar());
        if (code == null || code.isBlank() || !code.equals(code.strip())) {
            result.reject(code, "ruleCode", "规则编号不得为空或包含首尾空格");
        }
        if (platform == null || !PLATFORMS.contains(platform)) {
            result.reject(code, "platform", "平台必须为 ios、android 或 both");
        }
        if (scope == null || !ComplianceEngineConstant.PLATFORM_BOTH.equals(scope) && !scope.equals(platform)) {
            result.reject(code, "pillar", "规则分类不存在、未启用或平台范围不匹配");
        }
        if (rule.getSeverity() == null || !SEVERITIES.contains(rule.getSeverity())) {
            result.reject(code, "severity", "风险级别未注册");
        }
        if (!RuleConditionValidator.validMarkets(rule.getTargetMarkets())) {
            result.reject(code, "targetMarkets", "市场必须存在且唯一，GLOBAL 只能单独使用");
        }
    }

    /** 同一条件可对应不同条款，提示复核，保留独立规则和原有评分口径。 */
    private void checkDuplicate(RuleDefinitionModel rule, Map<RuleSignature, String> signatures,
            RuleValidationResult result) {
        List<String> markets = rule.getTargetMarkets();
        if (markets == null) {
            return;
        }
        Set<String> marketSet = new HashSet<>(markets);
        RuleSignature signature = new RuleSignature(rule.getPlatform(), marketSet, rule.getEvaluatorType(), rule.getCondition());
        String existing = signatures.putIfAbsent(signature, rule.getRuleCode());
        if (existing != null) {
            result.warn(rule.getRuleCode(), "condition", "与 " + existing + " 的适用范围和判断条件相同，请复核是否重复计分");
        }
    }

    /** 判断相同触发条件时不将严重程度和文案作为区分依据。 */
    private record RuleSignature(String platform, Set<String> markets, String type, JsonNode condition) {
    }
}
