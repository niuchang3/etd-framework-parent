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

/** 合规预检扫描历史与复查趋势记录实体。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "compliance_scan_history", excludeProperty = "tenantId")
public class ComplianceScanHistoryEntity extends BaseEntity {

    @TableField(fill = FieldFill.INSERT)
    @TableFieldExtend("0")
    @Version
    private Integer version;

    private String platform;

    private String appIdentifier;

    private String appVersion;

    private String releaseVersion;

    private Integer blockerCount;

    private Integer warningCount;

    private Integer infoCount;

    private Integer passedRuleCount;

    private Integer detectedSdkCount;

    private Integer complianceScore;

    private String failedRuleCodesJson;

    private String targetMarketsJson;

    private Instant scannedAt;
}
