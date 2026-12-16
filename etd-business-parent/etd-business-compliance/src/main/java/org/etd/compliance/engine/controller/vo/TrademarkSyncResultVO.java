package org.etd.compliance.engine.controller.vo;

import java.time.Instant;
import lombok.Data;

/** 开源商标数据源同步执行结果视图。 */
@Data
public class TrademarkSyncResultVO {

    private String sourceCode;
    private String sourceUrl;
    private int fetchedCount;
    private int insertedCount;
    private int updatedCount;
    private int skippedCount;
    private Instant syncedAt;
    private String errorMessage;
}
