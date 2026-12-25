package org.etd.compliance.engine.controller.vo;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.Data;

/** 命中的第三方 SDK 摘要视图。 */
@Data
public class DetectedSdkVO {

    /** 所属产品。 */
    private String productName;
    /** Apple 官方条目名。仅标注清单归属，不自动判定签名或清单合规。 */
    private String appleRequirement;
    /** 按框架实际目录列出直接隐私清单。未提供路径时需进一步核实。 */
    private Map<String, String> manifestFiles;
    /** 命中指纹的渠道。 */
    private String ecosystem;
    /** 命中指纹的标识。 */
    private String identifier;
    /** 版本门槛性质。 */
    private String versionKind;
    private String sdkCode;
    private String sdkName;
    private String sdkCategory;
    private String matchedBy;
    /** 本构建检出的最低已知版本，用于与最低要求比对。 */
    private String detectedVersion;
    /** 同一 SDK 全部已识别版本，避免后出现的旧版本被忽略。 */
    private Set<String> detectedVersions = new LinkedHashSet<>();
    private String minCompliantVersion;
    private Boolean versionCompliant;
    private String appAdsTxtDomain;
    private List<String> skadnetworkIds;
}
