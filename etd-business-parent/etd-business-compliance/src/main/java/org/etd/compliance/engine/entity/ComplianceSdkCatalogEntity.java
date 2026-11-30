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

/** 第三方 SDK 指纹与隐私广告合规映射目录实体。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "compliance_sdk_catalog", excludeProperty = "tenantId")
public class ComplianceSdkCatalogEntity extends BaseEntity {

    @TableField(fill = FieldFill.INSERT)
    @TableFieldExtend("0")
    @Version
    private Integer version;

    private String sdkCode;

    private String sdkName;

    private String sdkCategory;

    private String fingerprintsJson;

    private String minCompliantVersionJson;

    private String appAdsTxtDomain;

    private String applePrivacyManifestJson;

    private String googleDataSafetyJson;

    private String skadnetworkIdsJson;

    private String officialDocUrl;

    private String dataSafetyDocUrl;

    private String sourceRepoUrl;

    private Instant verifiedAt;

    private Integer sort;
}
