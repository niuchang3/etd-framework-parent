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
    private String guidelineRef;
    private String officialDocUrl;
    private String evaluatorType;
    private List<String> targetMarkets;
    private Boolean freePreview;
    private String title;
    private String summary;
    private String remediationStepsMd;
}
