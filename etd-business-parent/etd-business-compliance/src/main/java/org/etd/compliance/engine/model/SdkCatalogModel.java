package org.etd.compliance.engine.model;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import lombok.Data;

/** 解析后的内存态 SDK 合规目录模型。 */
@Data
public class SdkCatalogModel {

    private Long id;
    private String sdkCode;
    private String sdkName;
    private String sdkCategory;
    private Map<String, List<String>> fingerprints;
    private Map<String, String> minCompliantVersion;
    private String appAdsTxtDomain;
    private JsonNode applePrivacyManifest;
    private JsonNode googleDataSafety;
    private List<String> skadnetworkIds;
    private String officialDocUrl;
    private String dataSafetyDocUrl;
    private String sourceRepoUrl;
    private Instant verifiedAt;
    private Integer sort;
}
