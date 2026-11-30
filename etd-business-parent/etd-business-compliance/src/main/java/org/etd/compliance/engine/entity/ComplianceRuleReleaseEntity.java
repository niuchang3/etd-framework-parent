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

/** 合规规则集发布版本实体。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "compliance_rule_release", excludeProperty = "tenantId")
public class ComplianceRuleReleaseEntity extends BaseEntity {

    @TableField(fill = FieldFill.INSERT)
    @TableFieldExtend("0")
    @Version
    private Integer version;

    private String releaseVersion;

    private String releaseStatus;

    private String changeSummary;

    private String sourceCommit;

    private Instant publishedAt;
}
