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

    /** 每次生命周期操作递增，用于拒绝过期请求。 */
    @TableField(fill = FieldFill.INSERT)
    @TableFieldExtend("0")
    @Version
    private Integer version;

    /** 唯一且不可复用的发布名称。 */
    private String releaseVersion;
    /** 当前发布状态，取值见 RuleReleaseStatus。 */
    private String releaseStatus;
    /** 人工填写的变更原因和影响范围。 */
    private String changeSummary;
    /** 已封存目录依赖的执行器版本。 */
    private String executorVersion;
    /** 内容摘要，发布前和加载时均重新计算。 */
    private String snapshotHash;
    /** 不可变快照正文，只在显式读取单个版本时返回。 */
    @TableField(select = false)
    private String snapshotJson;
    /** 条款核实与回归测试记录引用。 */
    private String verificationRef;
    /** 已批准的计划生效时刻。 */
    private Instant scheduledAt;
    /** 最近一次激活时间，未发布时为空。 */
    private Instant publishedAt;
}
