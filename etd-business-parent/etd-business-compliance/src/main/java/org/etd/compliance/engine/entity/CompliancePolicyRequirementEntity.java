package org.etd.compliance.engine.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import java.time.LocalDate;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.etd.framework.starter.mybaits.core.BaseEntity;
import org.etd.framework.starter.mybaits.fill.annotation.TableFieldExtend;

/** 政策义务及适用范围实体。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "compliance_policy_requirement", excludeProperty = "tenantId")
public class CompliancePolicyRequirementEntity extends BaseEntity {

    /** 并发更新版本号。 */
    @TableField(fill = FieldFill.INSERT)
    @TableFieldExtend("0")
    @Version
    private Integer version;

    /** 义务唯一编码。 */
    private String requirementCode;

    /** 所属条款编码。 */
    private String clauseCode;

    /** 适用平台 ios、android 或 both。 */
    private String platform;

    /** 适用市场编码，GLOBAL 表示不限地区。 */
    private String marketCode;

    /** 适用应用类型或主体。 */
    private String appType;

    /** 具体触发条件。 */
    private String appliesWhen;

    /** 需要履行的具体义务。 */
    private String obligation;

    /** 已核实的例外或复核边界。 */
    private String exemptions;

    /** 官方生效日，未明确时留空。 */
    private LocalDate effectiveOn;

    /** 官方终止日，未明确时留空。 */
    private LocalDate endsOn;

    /** 获批延期截止日，不代表默认延期。 */
    private LocalDate extensionUntil;

    /** 已公布的下一阶段变化，未取得时留空。 */
    private String nextChange;
}
