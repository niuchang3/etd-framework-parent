package org.etd.compliance.engine.core;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.etd.compliance.engine.constant.CheckStatus;
import org.etd.compliance.engine.constant.EvidenceCode;
import org.etd.compliance.engine.controller.vo.AppAdsTxtProbeVO;
import org.etd.compliance.engine.controller.vo.ComplianceFindingVO;
import org.etd.compliance.engine.controller.vo.DetectedSdkVO;
import org.etd.compliance.engine.controller.vo.StoreApiProbeVO;
import org.etd.compliance.engine.evaluator.RuleContext;
import org.etd.compliance.engine.evaluator.RuleDecision;
import org.etd.compliance.engine.evaluator.RuleEvaluator;
import org.etd.compliance.engine.evaluator.RulePrerequisites;
import org.etd.compliance.engine.model.RuleDefinitionModel;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.model.ScanFacts;
import org.springframework.stereotype.Component;

/** 统一执行规则快照，按原始顺序隔离单条异常并汇总六态。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ComplianceRuleEngine {

    private final RuleEvaluatorRegistry registry;

    /**
     * 仅使用已取得的应用和网页观测，不执行商店请求。
     * @param request 当前构建事实
     * @param detectedSdks 已识别的 SDK
     * @param probeResult 网页探测结果，可为空
     * @param snapshot 本次规则快照
     * @param locale 报告语言
     * @return 每条规则的判断和六态统计
     */
    public EvaluationResult evaluate(
            ScanFacts request,
            List<DetectedSdkVO> detectedSdks,
            AppAdsTxtProbeVO probeResult,
            RuleEngineSnapshot snapshot,
            String locale) {
        return evaluate(request, detectedSdks, probeResult, null, snapshot, locale);
    }

    /**
     * 执行快照中的全部规则。单条异常归入 ERROR，继续处理后续规则。
     * @param request 当前构建事实
     * @param detectedSdks 已识别的 SDK
     * @param probeResult 网页探测结果，可为空
     * @param storeApiProbe 商店只读探测结果，可为空
     * @param snapshot 本次规则快照
     * @param locale 报告语言
     * @return 按快照顺序排列的判断和六态统计
     */
    public EvaluationResult evaluate(
            ScanFacts request,
            List<DetectedSdkVO> detectedSdks,
            AppAdsTxtProbeVO probeResult,
            StoreApiProbeVO storeApiProbe,
            RuleEngineSnapshot snapshot,
            String locale) {
        EvaluationResult result = new EvaluationResult();
        for (RuleDefinitionModel rule : snapshot.getRules()) {
            ComplianceFindingVO item = evaluateItem(rule, request, detectedSdks, probeResult, storeApiProbe, snapshot, locale);
            result.add(item);
        }
        return result;
    }

    /** 在规则边界隔离取证、执行及文案异常，异常日志不包含用户输入。 */
    private ComplianceFindingVO evaluateItem(RuleDefinitionModel rule, ScanFacts request,
            List<DetectedSdkVO> sdks, AppAdsTxtProbeVO probe, StoreApiProbeVO store,
            RuleEngineSnapshot snapshot, String locale) {
        Set<EvidenceCode> codes = Set.of();
        try {
            codes = RuleEvidence.resolveCodes(rule, request);
            RuleContext context = new RuleContext(rule, request, sdks, probe, store, snapshot, codes);
            RuleDecision decision = evaluateRule(context);
            return RuleResultRenderer.render(rule, decision, snapshot, locale);
        } catch (RuntimeException ex) {
            log.warn("规则 {} 的评估器 {} 执行失败，异常类型 {}", rule.getRuleCode(),
                    rule.getEvaluatorType(), ex.getClass().getSimpleName());
            Map<String, String> empty = Map.of();
            RuleDecision error = new RuleDecision(CheckReason.EXECUTION, codes, empty);
            return RuleResultRenderer.render(rule, error, snapshot, locale);
        }
    }

    /** 未注册类型不可执行。先核对场景与采集结果，部分证据只能支持已确定的问题或人工复核。 */
    private RuleDecision evaluateRule(RuleContext context) {
        RuleEvaluator evaluator = registry.require(context.rule().getEvaluatorType());
        Optional<CheckReason> prerequisite = RulePrerequisites.check(context);
        Optional<CheckReason> limitation = RuleEvidence.checkCollection(context);
        if (prerequisite.isPresent()) {
            CheckReason reason = prerequisite.get();
            if (reason == CheckReason.SCENARIO && context.facts().getEvidence().isAmbiguousDependencies()
                    && context.evidenceCodes().contains(EvidenceCode.RAW_DEPENDENCIES)) {
                return context.decide(CheckReason.DEPENDENCIES);
            }
            if (reason.getStatus() == CheckStatus.NOT_APPLICABLE || reason == CheckReason.EXECUTION) {
                return context.decide(reason);
            }
            return context.decide(limitation.orElse(reason));
        }
        if (limitation.isPresent() && limitation.get() != CheckReason.PARTIAL) {
            return context.decide(limitation.get());
        }
        RuleDecision decision = Objects.requireNonNull(evaluator.evaluate(context));
        if (limitation.isPresent() && decision.status() != CheckStatus.FAILED
                && decision.status() != CheckStatus.MANUAL_REVIEW && decision.status() != CheckStatus.ERROR) {
            return context.decide(CheckReason.PARTIAL);
        }
        return decision;
    }

    /** 本次快照的逐条结果、未通过的原始检查及完整六态计数。整改归并在报告汇总时执行。 */
    @Getter
    public static final class EvaluationResult {
        private final List<ComplianceFindingVO> checks = new ArrayList<>();
        private final List<ComplianceFindingVO> findings = new ArrayList<>();
        private final Map<CheckStatus, Integer> statusCounts = new EnumMap<>(CheckStatus.class);

        private EvaluationResult() {
            for (CheckStatus status : CheckStatus.values()) {
                statusCounts.put(status, 0);
            }
        }

        private void add(ComplianceFindingVO item) {
            checks.add(item);
            CheckStatus status = item.getStatus();
            statusCounts.put(status, statusCounts.get(status) + 1);
            if (status == CheckStatus.FAILED) {
                findings.add(item);
            }
        }
    }
}
