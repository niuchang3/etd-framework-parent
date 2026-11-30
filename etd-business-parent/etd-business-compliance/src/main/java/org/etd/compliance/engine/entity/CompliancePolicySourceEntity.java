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

/** 官方政策与 SDK 文档变更监控源实体。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "compliance_policy_source", excludeProperty = "tenantId")
public class CompliancePolicySourceEntity extends BaseEntity {

    @TableField(fill = FieldFill.INSERT)
    @TableFieldExtend("0")
    @Version
    private Integer version;

    private String sourceCode;

    private String platform;

    private String sourceType;

    private String sourceUrl;

    private String lastContentHash;

    private Instant lastCheckedAt;

    private Instant lastChangedAt;
}
