package org.etd.compliance.engine.model;

import java.util.Set;
import org.etd.compliance.engine.constant.CheckStatus;
import org.etd.compliance.engine.constant.EvidenceCode;

/**
 * 扫描当时的规则结论与实际依赖的证据类型，不从新执行器反推旧证据。
 * @param status 当时判定的六态
 * @param evidenceCodes 当时引用的证据编码，不包含原始值
 */
public record HistoricalCheck(CheckStatus status, Set<EvidenceCode> evidenceCodes) {
}
