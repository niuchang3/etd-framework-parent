package org.etd.compliance.engine.model;

import lombok.Data;

/** 规则多语言文案模型。 */
@Data
public class RuleI18nModel {

    private Long ruleId;
    private String locale;
    private String title;
    private String summary;
    private String remediationStepsMd;
    private String appealHint;
}
