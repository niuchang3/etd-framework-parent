package org.etd.compliance.engine.controller.vo;

import java.time.Instant;
import lombok.Data;

/** 合规规则引擎当前加载状态视图。 */
@Data
public class EngineStatusVO {

    private String releaseVersion;
    /** 与本次加载的完整规则内容对应的 SHA-256 摘要。 */
    private String snapshotHash;
    /** 实际运行本次规则的执行器版本。 */
    private String executorVersion;
    private Instant loadedAt;
    private int sdkCount;
    private int ruleCount;
    private int trademarkCount;
}
