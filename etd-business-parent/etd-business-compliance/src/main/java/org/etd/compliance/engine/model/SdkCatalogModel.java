package org.etd.compliance.engine.model;

import java.util.List;
import lombok.Data;
import org.etd.compliance.engine.model.SdkKnowledge.Dependency;
import org.etd.compliance.engine.model.SdkKnowledge.Fingerprint;
import org.etd.compliance.engine.model.SdkKnowledge.Policy;
import org.etd.compliance.engine.model.SdkKnowledge.Practice;
import org.etd.compliance.engine.model.SdkKnowledge.Source;
import org.etd.compliance.engine.model.SdkKnowledge.VersionRule;

/** 封存的模块档案，目录、匹配与申报模板共用同一份结构化依据。 */
@Data
public class SdkCatalogModel {
    /** 模块主键。 */
    private Long id;
    /** 产品编码。 */
    private String productCode;
    /** 产品名称。 */
    private String productName;
    /** 厂商品牌。 */
    private String vendor;
    /** 厂商资料入口。 */
    private String website;
    /** 规则引用的模块编码。 */
    private String sdkCode;
    /** 模块名称。 */
    private String sdkName;
    /** 模块分类。 */
    private String sdkCategory;
    /** 显示顺序。 */
    private Integer sort;
    /** 指纹。 */
    private List<Fingerprint> fingerprints;
    /** 版本依据。 */
    private List<VersionRule> versionRules;
    /** 模块依赖。 */
    private List<Dependency> dependencies;
    /** 数据行为线索。 */
    private List<Practice> practices;
    /** 政策与申报提示。 */
    private List<Policy> policies;
    /** 资料来源。 */
    private List<Source> sources;
}
