package org.etd.compliance.engine.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import java.math.BigDecimal;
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

    /** 关联本次待审构建，区分同一营销版本下的多次打包。 */
    private String buildIdentifier;

    /** 本次请求使用的采集协议版本，独立于执行器版本。 */
    private String evidenceProtocolVersion;

    /** 脱敏观测与字段状态快照，列表查询不加载大字段。 */
    @TableField(select = false)
    private String evidenceJson;

    /** 本次扫描固定使用的发布版本。 */
    private String releaseVersion;
    /** 仅保存规则编码、六态与引用的证据类型，不保存动态模板参数、凭据或原始证据。 */
    @TableField(select = false)
    private String checkStatusesJson;
    /** 与本次加载的完整规则内容对应的 SHA-256 摘要。 */
    private String snapshotHash;
    /** 实际运行本次规则的执行器版本。 */
    private String executorVersion;

    private Integer blockerCount;

    private Integer warningCount;

    private Integer infoCount;

    private Integer passedRuleCount;

    private Integer unknownRuleCount;

    private Integer notApplicableRuleCount;

    private Integer manualReviewRuleCount;

    private Integer errorRuleCount;

    private Integer detectedSdkCount;

    /** 原始未通过规则数，复数规则可以对应同一整改事项。 */
    private Integer failedRuleCount;

    /** 按最高等级计入阻断、警告或提示的独立整改事项总数。 */
    private Integer remediationCount;

    /** 证据不足的阻断级规则数。 */
    private Integer criticalUnknownRuleCount;

    /** 自动检查完成百分比。 */
    private BigDecimal completionRate;

    /** 已验证原始检查合规百分比。 */
    private BigDecimal verifiedComplianceRate;

    private String failedRuleCodesJson;

    private String targetMarketsJson;

    private Instant scannedAt;
}
