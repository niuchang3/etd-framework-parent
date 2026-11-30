package org.etd.compliance.engine.controller.vo;

import java.util.List;
import lombok.Data;

/** 命中的第三方 SDK 摘要视图。 */
@Data
public class DetectedSdkVO {

    private String sdkCode;
    private String sdkName;
    private String sdkCategory;
    private String matchedBy;
    private String detectedVersion;
    private String minCompliantVersion;
    private Boolean versionCompliant;
    private String appAdsTxtDomain;
    private List<String> skadnetworkIds;
}
