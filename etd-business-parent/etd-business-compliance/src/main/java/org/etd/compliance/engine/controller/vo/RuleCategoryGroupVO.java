package org.etd.compliance.engine.controller.vo;

import java.util.ArrayList;
import java.util.List;
import lombok.Data;

/** 单个合规场景分类及其下属检测项聚合视图（由数据库分类治理表驱动）。 */
@Data
public class RuleCategoryGroupVO {

    private String categoryCode;
    private String platformScope;
    private String name;
    private String description;
    private Integer sort;
    private int totalCount;
    private int blockerCount;
    private int warningCount;
    private int iosCount;
    private int androidCount;
    private List<RuleCatalogVO> rules = new ArrayList<RuleCatalogVO>();
}
