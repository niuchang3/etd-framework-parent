package org.etd.compliance.engine.model;

import java.time.Instant;
import java.util.List;

/**
 * 独立于已收录指纹的 Apple 指定 SDK 核对基准。
 * @param id 批次主键
 * @param edition 本地核对批次
 * @param expectedCount 官方原文条目数
 * @param sourceUrl 官方清单地址
 * @param verifiedAt 核对时间
 * @param entries 官方条目和预期模块
 */
public record AppleSdkList(Long id, String edition, int expectedCount, String sourceUrl, Instant verifiedAt,
        List<Entry> entries) {

    /**
     * 一行对应一项，不按别名或指纹数量展开。
     * @param officialName 官方名称
     * @param identifier iOS 规范名称样本
     * @param sdkCode 预期模块
     */
    public record Entry(String officialName, String identifier, String sdkCode) {
    }
}
