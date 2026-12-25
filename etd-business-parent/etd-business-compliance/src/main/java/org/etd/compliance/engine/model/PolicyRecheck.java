package org.etd.compliance.engine.model;

import java.time.Instant;

/** 修订后仍待复查的历史构建，禁止返回原始证据值。
 * @param historyId 历史记录编号
 * @param platform 扫描平台
 * @param appIdentifier 应用标识
 * @param buildIdentifier 构建标识
 * @param releaseVersion 历史扫描版本
 * @param snapshotHash 历史扫描快照摘要
 * @param scannedAt 历史扫描时间
 * @param ruleCodes 当时明确检查过的受影响规则编码，以逗号分隔
 */
public record PolicyRecheck(Long historyId, String platform, String appIdentifier, String buildIdentifier,
        String releaseVersion, String snapshotHash, Instant scannedAt, String ruleCodes) {
}
