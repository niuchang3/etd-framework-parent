package org.etd.compliance.engine.evaluator;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.etd.compliance.engine.constant.CheckStatus;
import org.etd.compliance.engine.constant.EvidenceCode;
import org.etd.compliance.engine.core.CheckReason;

/**
 * 一条规则的确定结果。状态由原因唯一决定，避免原因与统计口径不一致。
 * @param reason 检测原因
 * @param evidenceCodes 本条判断引用的证据字段
 * @param params 命中问题或人工复核时的结构化明细
 */
public record RuleDecision(CheckReason reason, Set<EvidenceCode> evidenceCodes, Map<String, String> params) {

    /** 结果独立持有参数，保留报告中证据字段的稳定顺序。 */
    public RuleDecision {
        Objects.requireNonNull(reason);
        Set<EvidenceCode> fields = new LinkedHashSet<>(evidenceCodes);
        evidenceCodes = Collections.unmodifiableSet(fields);
        Map<String, String> details = new LinkedHashMap<>(params);
        params = Collections.unmodifiableMap(details);
    }

    /** @return 与原因绑定的单条检测状态 */
    public CheckStatus status() {
        return reason.getStatus();
    }
}
