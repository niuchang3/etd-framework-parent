package org.etd.compliance.engine.model;

import java.time.Instant;
import java.util.List;
import lombok.Data;

/** 内存快照中的第三方品牌与商标风控目录模型。 */
@Data
public class TrademarkCatalogModel {

    private Long id;
    private String brandCode;
    private String brandName;
    private String brandCategory;
    private List<String> aliases;
    private String ownerEntity;
    private String riskLevel;
    private String matchScope;
    private String sourceCode;
    private String sourceUrl;
    private Instant verifiedAt;
    private Integer sort;
}
