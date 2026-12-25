package org.etd.compliance.engine.evaluator;

import org.etd.compliance.engine.constant.ComplianceEngineConstant;

/**
 * 每个实现只判定一个已注册类型。引擎先核对场景与证据，再同步调用无状态实现。
 * 实现可被多线程重复使用，不开启事务、不读写外部服务、不修改输入，也不拼装展示文案。
 */
public interface RuleEvaluator {

    /** @return 与规则目录 evaluator_type 一致的唯一编码，复用 ComplianceEngineConstant */
    String getType();

    /**
     * @param context 已完成适用性和必要输入检查的本次规则上下文
     * @return 明确的原因、对应六态、证据引用和展示参数，禁止返回空
     * @throws IllegalArgumentException 条件无法执行时抛出，由引擎隔离为单条检测异常
     */
    RuleDecision evaluate(RuleContext context);
}
