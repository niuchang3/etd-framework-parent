package org.etd.compliance.engine.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.etd.framework.starter.mybaits.core.BaseEntity;
import org.etd.framework.starter.mybaits.fill.annotation.TableFieldExtend;

/** 合规校验规则定义实体（语言无关逻辑）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "compliance_rule_definition", excludeProperty = "tenantId")
public class ComplianceRuleDefinitionEntity extends BaseEntity {

    @TableField(fill = FieldFill.INSERT)
    @TableFieldExtend("0")
    @Version
    private Integer version;

    private String ruleCode;

    private String seoSlug;

    private String pillar;

    private String platform;

    private String severity;

    private String guidelineRef;

    private String officialDocUrl;

    private String evaluatorType;

    private String conditionJson;

    private String targetMarketsJson;

    private Boolean isFreePreview;

    private Integer sort;
}
