package org.etd.compliance.engine.controller.vo;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.etd.compliance.engine.constant.EvidenceCode;
import lombok.Data;
import org.etd.compliance.engine.constant.CheckStatus;

/** 单条合规检查结果视图。 */
@Data
public class ComplianceFindingVO {

    /** 关联报告证据索引的字段集合，含本项尚未采集的字段。 */
    private Set<EvidenceCode> evidenceCodes = Set.of();
    private String ruleCode;
    private String seoSlug;
    private String pillar;
    private String severity;
    private CheckStatus status;
    /** 规则编写时记录的条款提示，待与正式依据核对。 */
    private String guidelineRef;
    /** 规则参考链接，不能直接推断检查点关联。 */
    private String officialDocUrl;
    /** 正式关联的政策检查点编码，独立于规则参考链接。 */
    private List<String> policyCheckpointCodes;
    private String title;
    private String summary;
    private String remediationStepsMd;
    private String appealHint;
    private Boolean freePreview;
    private Map<String, String> params;
}
