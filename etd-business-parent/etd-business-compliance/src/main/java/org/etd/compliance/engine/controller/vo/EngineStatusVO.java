package org.etd.compliance.engine.controller.vo;

import java.time.Instant;
import lombok.Data;

/** 合规规则引擎当前加载状态视图。 */
@Data
public class EngineStatusVO {

    private String releaseVersion;
    private Instant loadedAt;
    private int sdkCount;
    private int ruleCount;
    private int trademarkCount;
}
