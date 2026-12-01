package org.etd.compliance.engine.controller.vo;

import java.util.ArrayList;
import java.util.List;
import lombok.Data;

/** 合规检测能力全景目录视图（按平台统计 + 按数据库场景分类聚合下发）。 */
@Data
public class ComplianceCatalogVO {

    private String releaseVersion;
    private String locale;
    private String platformFilter;
    private int totalRuleCount;
    private int iosApplicableCount;
    private int androidApplicableCount;
    private int iosOnlyCount;
    private int androidOnlyCount;
    private int bothPlatformCount;
    private List<RuleCategoryGroupVO> categories = new ArrayList<RuleCategoryGroupVO>();
}
