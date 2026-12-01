package org.etd.compliance.engine.model;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import lombok.Data;

/** 解析后的内存态合规校验规则模型。 */
@Data
public class RuleDefinitionModel {

    private Long id;
    private String ruleCode;
    private String seoSlug;
    private String pillar;
    private String platform;
    private String severity;
    private String guidelineRef;
    private String officialDocUrl;
    private String evaluatorType;
    private JsonNode condition;
    private List<String> targetMarkets;
    private Boolean freePreview;
    private Integer sort;
}
