package org.etd.compliance.engine.model;

import lombok.Data;

/** 内存快照中的合规检测场景分类模型。 */
@Data
public class RuleCategoryModel {

    private Long id;
    private String categoryCode;
    private String platformScope;
    private String nameZh;
    private String nameEn;
    private String descriptionZh;
    private String descriptionEn;
    private Integer sort;

    /** 根据请求语言解析场景名称。 */
    public String resolveName(String locale) {
        if (locale != null && locale.toLowerCase().startsWith("zh")) {
            return this.nameZh;
        }
        return this.nameEn;
    }

    /** 根据请求语言解析场景说明。 */
    public String resolveDescription(String locale) {
        if (locale != null && locale.toLowerCase().startsWith("zh")) {
            return this.descriptionZh;
        }
        return this.descriptionEn;
    }
}
