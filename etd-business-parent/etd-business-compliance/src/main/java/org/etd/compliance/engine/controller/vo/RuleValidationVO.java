package org.etd.compliance.engine.controller.vo;

import org.etd.compliance.engine.model.RuleValidationResult;

/**
 * 规则校验与热刷新共用响应。只校验时 applied 始终为 false。
 * @param applied 本次是否已原子替换生效快照
 * @param active 当前实际生效的引擎版本及数量
 * @param validation 候选规则的校验报告，含阻断错误和复核提示
 */
public record RuleValidationVO(boolean applied, EngineStatusVO active, RuleValidationResult validation) {
}
