package org.etd.compliance.engine.evaluator;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.etd.compliance.engine.constant.EvidenceCode;
import org.etd.compliance.engine.controller.vo.AppAdsTxtProbeVO;
import org.etd.compliance.engine.controller.vo.DetectedSdkVO;
import org.etd.compliance.engine.controller.vo.StoreApiProbeVO;
import org.etd.compliance.engine.core.CheckReason;
import org.etd.compliance.engine.model.RuleDefinitionModel;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.model.ScanFacts;

/**
 * 单条规则的只读输入，不包含商店凭据和持久化组件。
 * @param rule 本次快照中的规则
 * @param facts 当前构建已归并的事实
 * @param sdks 本次识别的 SDK
 * @param probe 网页和域名采集结果，未采集时为空
 * @param store 商店采集结果，未采集时为空
 * @param snapshot 本次固定的目录快照
 * @param evidenceCodes 该规则引用的证据字段，含未取得的字段
 */
public record RuleContext(RuleDefinitionModel rule, ScanFacts facts, List<DetectedSdkVO> sdks,
        AppAdsTxtProbeVO probe, StoreApiProbeVO store, RuleEngineSnapshot snapshot, Set<EvidenceCode> evidenceCodes) {

    /** 领域判断不得增删调度阶段确定的证据引用。 */
    public RuleContext {
        evidenceCodes = Collections.unmodifiableSet(evidenceCodes);
    }

    /** 生成不附带问题参数的结论，适用性和证据检查也使用此入口。 */
    public RuleDecision decide(CheckReason reason) {
        Map<String, String> empty = Map.of();
        return new RuleDecision(reason, evidenceCodes, empty);
    }

    /** 多个独立信号均未命中时，仍须确认足以排除问题。 */
    RuleDecision verifyCompleteness(boolean complete) {
        return decide(complete ? CheckReason.VERIFIED : CheckReason.INPUT);
    }

    /** 仅明确命中违规条件时生成整改参数。 */
    RuleDecision violation(Map<String, String> params) {
        return new RuleDecision(CheckReason.VIOLATION, evidenceCodes, params);
    }

    /** 线索保留给人工核对，不计入违规。 */
    RuleDecision review(Map<String, String> params) {
        return new RuleDecision(CheckReason.REVIEW, evidenceCodes, params);
    }
}
