package org.etd.compliance.engine.controller.vo;

import java.util.List;
import lombok.Data;

/** 规则目录列表展示视图（含当前请求语言文案）。 */
@Data
public class RuleCatalogVO {

    private Long id;
    private String ruleCode;
    private String seoSlug;
    private String pillar;
    private String platform;
    private String severity;
    /** 规则编写时记录的条款提示，待与正式依据核对。 */
    private String guidelineRef;
    /** 规则参考链接，不能直接推断检查点关联。 */
    private String officialDocUrl;
    /** 正式关联的政策检查点编码，独立于规则参考链接。 */
    private List<String> policyCheckpointCodes;
    private String evaluatorType;
    private List<String> targetMarkets;
    private Boolean freePreview;
    private String title;
    private String summary;
    private String remediationStepsMd;
}
