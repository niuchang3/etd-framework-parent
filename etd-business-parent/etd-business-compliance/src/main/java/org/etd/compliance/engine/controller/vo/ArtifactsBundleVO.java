package org.etd.compliance.engine.controller.vo;

import lombok.Data;

/** 4 类商店可用合规交付物集合视图。 */
@Data
public class ArtifactsBundleVO {

    /** 合并生成的 Apple PrivacyInfo.xcprivacy XML 文本。 */
    private String applePrivacyManifestXml;

    /** 合并生成的 Google Play Data Safety CSV 文本。 */
    private String googleDataSafetyCsv;

    /** 缺失的 iOS SKAdNetworkItems XML 片段。 */
    private String missingSkAdNetworkXml;

    /** 防 Apple 2.1 首提秒拒的英文审核备注模板。 */
    private String reviewerNotesText;
}
