package org.etd.compliance.engine.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.etd.framework.starter.mybaits.core.BaseEntity;
import org.etd.framework.starter.mybaits.fill.annotation.TableFieldExtend;

/** 合规规则多语言文案与修复指南实体。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "compliance_rule_i18n", excludeProperty = "tenantId")
public class ComplianceRuleI18nEntity extends BaseEntity {

    @TableField(fill = FieldFill.INSERT)
    @TableFieldExtend("0")
    @Version
    private Integer version;

    private Long ruleId;

    private String locale;

    private String title;

    private String summary;

    private String remediationStepsMd;

    private String appealHint;
}
