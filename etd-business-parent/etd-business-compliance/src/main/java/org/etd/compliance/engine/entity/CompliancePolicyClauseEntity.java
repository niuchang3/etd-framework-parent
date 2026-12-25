package org.etd.compliance.engine.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import java.time.Instant;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.etd.framework.starter.mybaits.core.BaseEntity;
import org.etd.framework.starter.mybaits.fill.annotation.TableFieldExtend;

/** 官方文件条款实体。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "compliance_policy_clause", excludeProperty = "tenantId")
public class CompliancePolicyClauseEntity extends BaseEntity {

    /** 并发更新版本号。 */
    @TableField(fill = FieldFill.INSERT)
    @TableFieldExtend("0")
    @Version
    private Integer version;

    /** 条款唯一编码。 */
    private String clauseCode;

    /** 原文来源编码。 */
    private String sourceCode;

    /** 原文条款编号或小节位置。 */
    private String locator;

    /** 条款中文主题。 */
    private String title;

    /** 对照官方原文的时间，独立于巡检时间和人工审批。 */
    private Instant verifiedAt;
}
