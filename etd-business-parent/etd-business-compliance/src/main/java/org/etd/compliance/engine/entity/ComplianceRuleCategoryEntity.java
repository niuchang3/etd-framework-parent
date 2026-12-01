package org.etd.compliance.engine.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.etd.framework.starter.mybaits.core.BaseEntity;
import org.etd.framework.starter.mybaits.fill.annotation.TableFieldExtend;

/** 合规检测场景分类治理实体。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "compliance_rule_category", excludeProperty = "tenantId")
public class ComplianceRuleCategoryEntity extends BaseEntity {

    @TableField(fill = FieldFill.INSERT)
    @TableFieldExtend("0")
    @Version
    private Integer version;

    private String categoryCode;

    private String platformScope;

    private String nameZh;

    private String nameEn;

    private String descriptionZh;

    private String descriptionEn;

    private Integer sort;
}
