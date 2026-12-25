package org.etd.compliance.engine.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.etd.framework.starter.mybaits.core.BaseEntity;
import org.etd.framework.starter.mybaits.fill.annotation.TableFieldExtend;

/** 检查点与规则的关联实体。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "compliance_policy_checkpoint_rule", excludeProperty = "tenantId")
public class CompliancePolicyCheckpointRuleEntity extends BaseEntity {

    /** 并发更新版本号。 */
    @TableField(fill = FieldFill.INSERT)
    @TableFieldExtend("0")
    @Version
    private Integer version;

    /** 所关联的检查点编码。 */
    private String checkpointCode;

    /** 规则目录的稳定编码。 */
    private String ruleCode;
}
