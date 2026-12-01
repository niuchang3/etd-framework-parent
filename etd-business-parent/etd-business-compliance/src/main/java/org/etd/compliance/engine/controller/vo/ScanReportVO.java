package org.etd.compliance.engine.controller.vo;

import java.time.Instant;
import java.util.List;
import lombok.Data;

/** 合规扫描完整体检报告视图。 */
@Data
public class ScanReportVO {

    private String releaseVersion;
    private String platform;
    private String appIdentifier;
    private String appVersion;
    private String locale;
    private Instant scannedAt;
    private int blockerCount;
    private int warningCount;
    private int infoCount;
    private int passedRuleCount;
    private int skippedRuleCount;
    private List<DetectedSdkVO> detectedSdks;
    private List<String> unknownDependencies;
    private List<ComplianceFindingVO> findings;
    private List<ComplianceFindingVO> passedChecks;
    private List<ComplianceFindingVO> skippedChecks;
    private AppAdsTxtProbeVO domainProbe;
    private ArtifactsBundleVO artifacts;
}
