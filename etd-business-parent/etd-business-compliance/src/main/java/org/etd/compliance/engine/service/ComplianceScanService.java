package org.etd.compliance.engine.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.etd.compliance.engine.constant.CheckStatus;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.controller.dto.ScanRequestDTO;
import org.etd.compliance.engine.controller.vo.AppAdsTxtProbeVO;
import org.etd.compliance.engine.controller.vo.ArtifactsBundleVO;
import org.etd.compliance.engine.controller.vo.ComplianceFindingVO;
import org.etd.compliance.engine.controller.vo.DetectedSdkVO;
import org.etd.compliance.engine.controller.vo.ScanReportVO;
import org.etd.compliance.engine.controller.vo.StoreApiProbeVO;
import org.etd.compliance.engine.converter.ScanHistoryConverter;
import org.etd.compliance.engine.core.ArtifactGenerator;
import org.etd.compliance.engine.core.ComplianceRuleEngine;
import org.etd.compliance.engine.core.DomainComplianceProber;
import org.etd.compliance.engine.core.EvidenceResolver;
import org.etd.compliance.engine.core.OnlineEvidence;
import org.etd.compliance.engine.core.RuleEngineSnapshotManager;
import org.etd.compliance.engine.core.ScanSummary;
import org.etd.compliance.engine.core.SdkFingerprintMatcher;
import org.etd.compliance.engine.core.StoreApiProbeService;
import org.etd.compliance.engine.entity.ComplianceScanHistoryEntity;
import org.etd.compliance.engine.entity.ComplianceUnknownSdkStatEntity;
import org.etd.compliance.engine.mapper.ComplianceScanHistoryMapper;
import org.etd.compliance.engine.mapper.ComplianceUnknownSdkStatMapper;
import org.etd.compliance.engine.model.EvidenceIndex;
import org.etd.compliance.engine.model.HistoricalCheck;
import org.etd.compliance.engine.model.PolicyRecheck;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.model.ScanFacts;
import org.etd.framework.common.core.exception.ApiRuntimeException;
import org.springframework.stereotype.Service;

/** 合规扫描核心编排服务：串联指纹识别、在线探测、规则评估、交付物合成、历史落库与未知 SDK 统计。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ComplianceScanService {
    /** 复查清单每批读取的构建数。 */
    private static final int RECHECK_PAGE_SIZE = 50;

    private final RuleEngineSnapshotManager snapshotManager;
    private final SdkFingerprintMatcher fingerprintMatcher;
    private final DomainComplianceProber domainProber;
    private final StoreApiProbeService storeApiProbeService;
    private final ComplianceRuleEngine ruleEngine;
    private final ArtifactGenerator artifactGenerator;
    private final ComplianceUnknownSdkStatMapper unknownSdkStatMapper;
    private final ComplianceScanHistoryMapper scanHistoryMapper;
    private final ObjectMapper objectMapper;

    /** 执行一次完整合规体检扫描。 */
    public ScanReportVO scan(ScanRequestDTO input, String locale) {
        // 入参解析、探测和计算可能跨过版本切换，整次调用只读取一次已发布引用。
        RuleEngineSnapshot snapshot = snapshotManager.getSnapshot();
        ScanFacts request = EvidenceResolver.resolve(input);
        SdkFingerprintMatcher.MatchResult matchResult =
                fingerprintMatcher.match(request, snapshot);

        if (!matchResult.getAmbiguousDependencies().isEmpty()) {
            request.getEvidence().markAmbiguousDependencies();
        }
        recordUnknownSdksSafely(request.getPlatform(), matchResult.getUnknownDependencies());

        StoreApiProbeVO storeApiProbe = storeApiProbeService.probeIfConfigured(input);
        AppAdsTxtProbeVO probeResult = executeProbeIfNeeded(request, matchResult.getDetectedSdks());
        EvidenceIndex index = request.getEvidence();
        OnlineEvidence online = new OnlineEvidence(index, input.getBuildIdentifier(), input.getAppVersion());
        online.addProbes(probeResult, storeApiProbe);
        ComplianceRuleEngine.EvaluationResult evalResult = ruleEngine.evaluate(
                request, matchResult.getDetectedSdks(), probeResult, storeApiProbe, snapshot, locale);
        ArtifactsBundleVO artifacts = artifactGenerator.generate(
                request, matchResult.getDetectedSdks(), snapshot);

        ScanReportVO report = buildReport(
                request, locale, snapshot, matchResult, probeResult, storeApiProbe, evalResult, artifacts);
        report.setBuildIdentifier(input.getBuildIdentifier());
        report.setEvidenceProtocolVersion(input.getEvidenceProtocolVersion());
        report.setEvidenceStates(index.getStates());
        report.setEvidence(index.getReportEvidence());
        ScanSummary.summarize(report, snapshot, matchResult);
        recordScanHistory(request, report);
        return report;
    }

    /** 查询最近扫描历史记录（支持按包名过滤）。 */
    public List<ComplianceScanHistoryEntity> listScanHistory(String appIdentifier, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 200));
        LambdaQueryWrapper<ComplianceScanHistoryEntity> query =
                new LambdaQueryWrapper<ComplianceScanHistoryEntity>();
        if (appIdentifier != null && !appIdentifier.isBlank()) {
            query.eq(ComplianceScanHistoryEntity::getAppIdentifier, appIdentifier.trim());
        }
        query.orderByDesc(ComplianceScanHistoryEntity::getScannedAt);
        query.last("limit " + safeLimit);
        return scanHistoryMapper.selectList(query);
    }

    /** 账号级存量应用连坐风险巡检：筛出长期未复扫（僵尸包）或最近一次扫描仍有阻断项的应用。 */
    public List<ComplianceScanHistoryEntity> listStalePortfolioApps(int staleDays) {
        int safeDays = Math.max(7, Math.min(staleDays, 365));
        Instant cutoff = Instant.now().minus(safeDays, ChronoUnit.DAYS);
        LambdaQueryWrapper<ComplianceScanHistoryEntity> query =
                new LambdaQueryWrapper<ComplianceScanHistoryEntity>();
        query.orderByDesc(ComplianceScanHistoryEntity::getScannedAt);
        query.last("limit 500");
        List<ComplianceScanHistoryEntity> recentScans = scanHistoryMapper.selectList(query);
        Map<String, ComplianceScanHistoryEntity> latestByApp =
                new LinkedHashMap<String, ComplianceScanHistoryEntity>();
        for (ComplianceScanHistoryEntity item : recentScans) {
            String key = item.getPlatform() + ":" + item.getAppIdentifier();
            if (!latestByApp.containsKey(key)) {
                latestByApp.put(key, item);
            }
        }
        List<ComplianceScanHistoryEntity> riskyApps = new ArrayList<ComplianceScanHistoryEntity>();
        for (ComplianceScanHistoryEntity latest : latestByApp.values()) {
            boolean isStale = latest.getScannedAt() == null || latest.getScannedAt().isBefore(cutoff);
            boolean hasBlocker = latest.getBlockerCount() != null && latest.getBlockerCount() > 0;
            if (isStale || hasBlocker) {
                riskyApps.add(latest);
            }
        }
        return riskyApps;
    }

    /** 只持久化脱敏摘要和证据编码，写入失败时不能把无历史依据的报告当成成功返回。 */
    private void recordScanHistory(ScanFacts request, ScanReportVO report) {
        try {
            ComplianceScanHistoryEntity history = ScanHistoryConverter.INSTANCE.toHistory(report);
            Map<String, Object> evidence = request.getEvidence().getHistorySnapshot();
            String evidenceJson = objectMapper.writeValueAsString(evidence);
            history.setEvidenceJson(evidenceJson);
            fillStatusCounts(report, history);
            history.setDetectedSdkCount(report.getDetectedSdks().size());
            List<String> failedCodes = new ArrayList<String>();
            Map<String, HistoricalCheck> statuses = new LinkedHashMap<>();
            for (ComplianceFindingVO check : report.getChecks()) {
                HistoricalCheck item = new HistoricalCheck(check.getStatus(), check.getEvidenceCodes());
                statuses.put(check.getRuleCode(), item);
                if (check.getStatus() == CheckStatus.FAILED) {
                    failedCodes.add(check.getRuleCode());
                }
            }
            String statusesJson = objectMapper.writeValueAsString(statuses);
            history.setCheckStatusesJson(statusesJson);
            String codesJson = objectMapper.writeValueAsString(failedCodes);
            String marketsJson = objectMapper.writeValueAsString(request.getTargetMarkets());
            history.setFailedRuleCodesJson(codesJson);
            history.setTargetMarketsJson(marketsJson);
            if (scanHistoryMapper.insert(history) != 1) {
                throw new ApiRuntimeException("扫描历史保存失败");
            }
        } catch (JsonProcessingException ex) {
            throw new ApiRuntimeException("扫描历史序列化失败");
        }
    }

    /** 按变化编号和历史游标查询结案后的复查候选，不将旧结论自动升级为风险。 */
    public List<PolicyRecheck> listPolicyRechecks(Long changeId, Long before) {
        return scanHistoryMapper.selectRecheckList(changeId, before, RECHECK_PAGE_SIZE);
    }

    /** 按扫描记录、发布版本和快照摘要同时定位，仅读取当时的逐条结论。 */
    public Map<String, HistoricalCheck> readStatuses(Long id, String version, String hash) {
        LambdaQueryWrapper<ComplianceScanHistoryEntity> query = new LambdaQueryWrapper<>();
        query.select(ComplianceScanHistoryEntity::getCheckStatusesJson);
        query.eq(ComplianceScanHistoryEntity::getId, id);
        query.eq(ComplianceScanHistoryEntity::getReleaseVersion, version);
        query.eq(ComplianceScanHistoryEntity::getSnapshotHash, hash);
        ComplianceScanHistoryEntity history = scanHistoryMapper.selectOne(query);
        if (history == null || history.getCheckStatusesJson() == null) {
            throw new ApiRuntimeException("未找到对应的历史结论");
        }
        try {
            TypeReference<Map<String, HistoricalCheck>> type = new TypeReference<>() { };
            return objectMapper.readValue(history.getCheckStatusesJson(), type);
        } catch (JsonProcessingException ex) {
            throw new ApiRuntimeException("历史结论内容无效");
        }
    }

    private void fillStatusCounts(ScanReportVO report, ComplianceScanHistoryEntity history) {
        Map<CheckStatus, Integer> counts = report.getStatusCounts();
        history.setPassedRuleCount(counts.get(CheckStatus.PASSED));
        history.setUnknownRuleCount(counts.get(CheckStatus.UNKNOWN));
        history.setNotApplicableRuleCount(counts.get(CheckStatus.NOT_APPLICABLE));
        history.setManualReviewRuleCount(counts.get(CheckStatus.MANUAL_REVIEW));
        history.setErrorRuleCount(counts.get(CheckStatus.ERROR));
        history.setFailedRuleCount(counts.get(CheckStatus.FAILED));
    }

    private AppAdsTxtProbeVO executeProbeIfNeeded(ScanFacts request, List<DetectedSdkVO> detectedSdks) {
        if (Boolean.TRUE.equals(request.getSkipDomainProbe())) {
            return null;
        }
        boolean hasDomain = request.getDeveloperDomain() != null && !request.getDeveloperDomain().isBlank();
        boolean hasPrivacyUrl = request.getPrivacyPolicyUrl() != null && !request.getPrivacyPolicyUrl().isBlank();
        boolean hasLandingUrl = request.getAdLandingPageUrl() != null && !request.getAdLandingPageUrl().isBlank();
        boolean hasSupportUrl = request.getSupportUrl() != null && !request.getSupportUrl().isBlank();
        if (!hasDomain && !hasPrivacyUrl && !hasLandingUrl && !hasSupportUrl) {
            return null;
        }
        AppAdsTxtProbeVO probeResult = hasDomain
                ? domainProber.probeAppAdsTxt(
                        request.getDeveloperDomain(), collectAdDomains(detectedSdks), request.getAdMobAppId())
                : new AppAdsTxtProbeVO();
        if (hasPrivacyUrl) {
            domainProber.probePrivacyPolicyUrl(
                    request.getPrivacyPolicyUrl(),
                    detectedSdks,
                    request.getDeveloperEntityName(),
                    request.getDeveloperContactEmail(),
                    probeResult);
        }
        if (hasDomain && Boolean.TRUE.equals(request.getCheckDeepLinks())) {
            domainProber.probeDeepLinkWellKnown(
                    request.getDeveloperDomain(), request.getPlatform(), request.getAppIdentifier(), probeResult);
        }
        if (hasLandingUrl) {
            domainProber.probeAdLandingPage(request.getAdLandingPageUrl(), probeResult);
        }
        if (hasSupportUrl) {
            domainProber.probeSupportUrl(request.getSupportUrl(), probeResult);
        }
        return probeResult;
    }

    private List<String> collectAdDomains(List<DetectedSdkVO> detectedSdks) {
        Set<String> domains = new LinkedHashSet<String>();
        for (DetectedSdkVO sdk : detectedSdks) {
            if (sdk.getAppAdsTxtDomain() != null && !sdk.getAppAdsTxtDomain().isBlank()) {
                domains.add(sdk.getAppAdsTxtDomain());
            }
        }
        return new ArrayList<String>(domains);
    }

    private void recordUnknownSdksSafely(String platform, List<String> unknownDeps) {
        if (unknownDeps == null || unknownDeps.isEmpty()) {
            return;
        }
        for (String rawDep : unknownDeps) {
            try {
                upsertUnknownSdk(platform, rawDep);
            } catch (Exception ex) {
                log.debug("Skip unknown sdk stat update for {}: {}", rawDep, ex.getMessage());
            }
        }
    }

    private void upsertUnknownSdk(String platform, String rawIdentifier) {
        Long id = IdWorker.getId();
        Instant now = Instant.now();
        unknownSdkStatMapper.upsertHitCount(id, platform, rawIdentifier, now);
    }

    private ScanReportVO buildReport(
            ScanFacts request,
            String locale,
            RuleEngineSnapshot snapshot,
            SdkFingerprintMatcher.MatchResult matchResult,
            AppAdsTxtProbeVO probeResult,
            StoreApiProbeVO storeApiProbe,
            ComplianceRuleEngine.EvaluationResult evalResult,
            ArtifactsBundleVO artifacts) {
        ScanReportVO report = new ScanReportVO();
        report.setReleaseVersion(snapshot.getReleaseVersion());
        report.setSnapshotHash(snapshot.getSnapshotHash());
        report.setExecutorVersion(snapshot.getExecutorVersion());
        report.setPlatform(request.getPlatform());
        report.setAppIdentifier(request.getAppIdentifier());
        report.setAppVersion(request.getAppVersion());
        report.setLocale(locale);
        report.setScannedAt(Instant.now());
        report.setStatusCounts(evalResult.getStatusCounts());
        report.setChecks(evalResult.getChecks());
        report.setDetectedSdks(matchResult.getDetectedSdks());
        report.setAmbiguousDependencies(matchResult.getAmbiguousDependencies());
        report.setUnknownDependencies(matchResult.getUnknownDependencies());
        report.setDomainProbe(probeResult);
        report.setStoreApiProbe(storeApiProbe);
        report.setArtifacts(artifacts);
        return report;
    }
}
