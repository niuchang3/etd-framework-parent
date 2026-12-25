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

/** 官方政策文件与辅助巡检源，登记和巡检独立配置。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "compliance_policy_source", excludeProperty = "tenantId")
public class CompliancePolicySourceEntity extends BaseEntity {

    /** 并发更新版本号。 */
    @TableField(fill = FieldFill.INSERT)
    @TableFieldExtend("0")
    @Version
    private Integer version;

    /** 来源唯一编码。 */
    private String sourceCode;

    /** 原始文件或订阅渠道的可读名称。 */
    private String sourceName;

    /** 官方一手资料才允许作为政策条款的来源。 */
    private Boolean official;

    /** 是否授权现有定时和手动巡检访问该地址。 */
    private Boolean monitorEnabled;

    /** 发布机构或渠道编码。 */
    private String platform;

    /** 来源的文档或抓取类型。 */
    private String sourceType;

    /** 文件原文或巡检地址。 */
    private String sourceUrl;

    /** 核验官方文件身份所需的英文标题片段。 */
    private String monitorTitle;

    /** 最近一次响应状态，未连接为 0。 */
    private Integer lastHttpStatus;

    /** 最近一次失败原因。 */
    private String lastError;

    /** 最近一次实际访问地址。 */
    private String lastResolvedUrl;

    /** 上次成功巡检的正文摘要。 */
    private String lastContentHash;

    /** 上次巡检时间。 */
    private Instant lastCheckedAt;

    /** 上次发现正文变化的时间。 */
    private Instant lastChangedAt;
}
