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

/** 扫描未命中未知 SDK 频次统计实体。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "compliance_unknown_sdk_stat", excludeProperty = "tenantId")
public class ComplianceUnknownSdkStatEntity extends BaseEntity {

    @TableField(fill = FieldFill.INSERT)
    @TableFieldExtend("0")
    @Version
    private Integer version;

    private String platform;

    private String rawIdentifier;

    private Long hitCount;

    private Instant lastSeenAt;
}
