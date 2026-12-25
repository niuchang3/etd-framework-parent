package org.etd.compliance.engine.model;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import org.etd.compliance.engine.constant.CollectionIssue;
import org.etd.compliance.engine.constant.CollectionStatus;
import org.etd.compliance.engine.constant.EvidenceCode;
import org.etd.compliance.engine.constant.EvidenceConfidence;
import org.etd.compliance.engine.constant.EvidenceScope;
import org.etd.compliance.engine.constant.EvidenceSource;

/**
 * 可追溯的单项证据。相同字段允许多个来源并存，禁止按到达顺序覆盖。
 * @param evidenceCode 检查对象
 * @param sourceType 观测来源
 * @param collectionScope 实际采集范围，独立于文件位置和采集器版本
 * @param collectionIssue 非完整观测的结构化原因，禁止提交异常原文
 * @param collectionStatus 原始观测的完整性
 * @param value 实际值
 * @param sourceLocation 相对文件位置或采集入口
 * @param collectedAt 采集时刻
 * @param collectorVersion 采集器版本
 * @param buildIdentifier 所属构建
 * @param appVersion 应用版本
 * @param confidence 按采集状态和来源推导的可信度
 * @param currentBuild 是否属于本次待审构建
 */
public record ScanEvidence(EvidenceCode evidenceCode, EvidenceSource sourceType,
        EvidenceScope collectionScope, CollectionIssue collectionIssue,
        CollectionStatus collectionStatus, JsonNode value, String sourceLocation,
        Instant collectedAt, String collectorVersion, String buildIdentifier,
        String appVersion, EvidenceConfidence confidence, boolean currentBuild) {
}
