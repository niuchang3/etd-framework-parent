package org.etd.compliance.engine.controller.vo;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import lombok.Data;
import org.etd.compliance.engine.constant.CheckStatus;
import org.etd.compliance.engine.constant.CollectionStatus;
import org.etd.compliance.engine.constant.EvidenceCode;
import org.etd.compliance.engine.model.ScanEvidence;

/** 合规扫描完整体检报告视图。 */
@Data
public class ScanReportVO {

    /** 本次待审构建唯一标识。 */
    private String buildIdentifier;

    /** 本次请求使用的采集协议版本，独立于执行器版本。 */
    private String evidenceProtocolVersion;
    /** 各字段在当前构建归并后的采集状态。 */
    private Map<EvidenceCode, CollectionStatus> evidenceStates;
    /** 每个来源单独保留，敏感值不予回显。 */
    private List<ScanEvidence> evidence;
    private String releaseVersion;
    /** 与本次加载的完整规则内容对应的 SHA-256 摘要。 */
    private String snapshotHash;
    /** 实际运行本次规则的执行器版本。 */
    private String executorVersion;
    private String platform;
    private String appIdentifier;
    private String appVersion;
    private String locale;
    private Instant scannedAt;
    /** 自动检查分母，不含已确认不适用和人工检查。 */
    private int automaticRuleCount;
    /** 已通过或未通过的原始检查数。 */
    private int verifiedRuleCount;
    /** 证据不足、人工确认及检测异常的原始检查数。 */
    private int pendingRuleCount;
    /** 证据不足中按目录级别本应阻断的检查数。 */
    private int criticalUnknownRuleCount;
    /** 百分比，分母为零时不计算。 */
    private BigDecimal completionRate;
    /** 已验证项目合规率，不能用于推断商店审核通过概率。 */
    private BigDecimal verifiedComplianceRate;
    /** 按根因归并后的整改总数，等于下列三个风险等级计数之和。 */
    private int remediationCount;
    private List<RemediationItemVO> remediations;
    /** 本次明确通过且能定位到同一对象的规则，供复扫确认是否修复。 */
    private Map<String, List<String>> verifiedRemediations;
    private int blockerCount;
    private int warningCount;
    private int infoCount;
    private Map<CheckStatus, Integer> statusCounts;
    private List<DetectedSdkVO> detectedSdks;
    /** 指纹同时命中多个模块，仅作候选展示。 */
    private Map<String, List<String>> ambiguousDependencies;
    private List<String> unknownDependencies;
    private List<ComplianceFindingVO> checks;
    private AppAdsTxtProbeVO domainProbe;
    private StoreApiProbeVO storeApiProbe;
    private ArtifactsBundleVO artifacts;
}
