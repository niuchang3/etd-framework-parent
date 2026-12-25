package org.etd.compliance.engine.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.etd.framework.starter.mybaits.core.BaseEntity;
import org.etd.framework.starter.mybaits.fill.annotation.TableFieldExtend;

/** 政策检查点实体。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "compliance_policy_checkpoint", excludeProperty = "tenantId")
public class CompliancePolicyCheckpointEntity extends BaseEntity {

    /** 并发更新版本号。 */
    @TableField(fill = FieldFill.INSERT)
    @TableFieldExtend("0")
    @Version
    private Integer version;

    /** 检查点唯一编码。 */
    private String checkpointCode;

    /** 所属政策义务编码。 */
    private String requirementCode;

    /** 单个可独立核实的问题。 */
    private String question;

    /** 验证所需证据，不代表已经取得。 */
    private String evidenceNeeded;

    /** 必须人工复核的范围或判断限制。 */
    private String reviewBoundary;
}
