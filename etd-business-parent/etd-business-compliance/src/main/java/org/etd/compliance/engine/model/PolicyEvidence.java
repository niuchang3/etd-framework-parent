package org.etd.compliance.engine.model;

/** 变更前后存档的只读投影。
 * @param previousHash 旧摘要
 * @param previousText 原文
 * @param currentText 新正文
 * @param impactJson 巡检时冻结的候选影响
 */
public record PolicyEvidence(String previousHash, String previousText, String currentText, String impactJson) {
}
