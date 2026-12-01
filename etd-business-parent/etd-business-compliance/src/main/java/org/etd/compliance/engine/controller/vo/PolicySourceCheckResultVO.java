package org.etd.compliance.engine.controller.vo;

import java.time.Instant;
import lombok.Data;

/** 官方政策源巡检单项结果视图。 */
@Data
public class PolicySourceCheckResultVO {

    private String sourceCode;
    private String platform;
    private String sourceUrl;
    private int httpStatus;
    private boolean changed;
    private boolean baselineInitialized;
    private String previousHash;
    private String currentHash;
    private Instant checkedAt;
    private String errorMessage;
}
