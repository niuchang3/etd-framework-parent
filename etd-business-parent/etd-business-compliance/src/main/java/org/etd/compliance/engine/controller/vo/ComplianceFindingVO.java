package org.etd.compliance.engine.controller.vo;

import java.util.Map;
import lombok.Data;

/** 单条合规校验命中问题视图。 */
@Data
public class ComplianceFindingVO {

    private String ruleCode;
    private String seoSlug;
    private String pillar;
    private String severity;
    private String status;
    private String guidelineRef;
    private String officialDocUrl;
    private String title;
    private String summary;
    private String remediationStepsMd;
    private String appealHint;
    private Boolean freePreview;
    private Map<String, String> params;
}
