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

/** 第三方品牌与商标冒充风控目录实体。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "compliance_trademark_catalog", excludeProperty = "tenantId")
public class ComplianceTrademarkCatalogEntity extends BaseEntity {

    @TableField(fill = FieldFill.INSERT)
    @TableFieldExtend("0")
    @Version
    private Integer version;

    private String brandCode;

    private String brandName;

    private String brandCategory;

    private String aliasesJson;

    private String ownerEntity;

    private String riskLevel;

    private String matchScope;

    private String sourceCode;

    private String sourceUrl;

    private Instant verifiedAt;

    private Integer sort;
}
