package org.etd.compliance.engine.model;

import org.etd.compliance.engine.core.PolicyDifference;

/** 单个变更的证据、复核和影响数据。
 * @param change 巡检和人工处置记录
 * @param previousHash 变化前正文摘要
 * @param previousText 原规范化正文
 * @param currentText 新规范化正文
 * @param difference 增删的段落
 * @param impact 仅官方文件提供候选清单
 */
public record PolicyChangeDetail(PolicyChange change, String previousHash, String previousText, String currentText,
        PolicyDifference difference, PolicyImpact impact) {
}
