package org.etd.compliance.engine.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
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
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.controller.dto.ScanRequestDTO;
import org.etd.compliance.engine.controller.vo.AppAdsTxtProbeVO;
import org.etd.compliance.engine.controller.vo.ArtifactsBundleVO;
import org.etd.compliance.engine.controller.vo.ComplianceFindingVO;
import org.etd.compliance.engine.controller.vo.DetectedSdkVO;
import org.etd.compliance.engine.controller.vo.ScanReportVO;
import org.etd.compliance.engine.core.ArtifactGenerator;
import org.etd.compliance.engine.core.ComplianceRuleEngine;
import org.etd.compliance.engine.core.DomainComplianceProber;
import org.etd.compliance.engine.core.RuleEngineSnapshotManager;
import org.etd.compliance.engine.core.SdkFingerprintMatcher;
import org.etd.compliance.engine.entity.ComplianceScanHistoryEntity;
import org.etd.compliance.engine.entity.ComplianceUnknownSdkStatEntity;
import org.etd.compliance.engine.mapper.ComplianceScanHistoryMapper;
import org.etd.compliance.engine.mapper.ComplianceUnknownSdkStatMapper;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.springframework.stereotype.Service;

/** 合规扫描核心编排服务：串联指纹识别、在线探测、规则评估、交付物合成、历史落库与未知 SDK 统计。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ComplianceScanService {

    private final RuleEngineSnapshotManager snapshotManager;
    private final SdkFingerprintMatcher fingerprintMatcher;
    private final DomainComplianceProber domainProber;
    private final ComplianceRuleEngine ruleEngine;
    private final ArtifactGenerator artifactGenerator;
    private final ComplianceUnknownSdkStatMapper unknownSdkStatMapper;
    private final ComplianceScanHistoryMapper scanHistoryMapper;
    private final ObjectMapper objectMapper;

    /** 执行一次完整合规体检扫描。 */
    public ScanReportVO scan(ScanRequestDTO request, String locale) {
        RuleEngineSnapshot snapshot = snapshotManager.getSnapshot();
        SdkFingerprintMatcher.MatchResult matchResult =
                fingerprintMatcher.match(request.getPlatform(), request.getRawDependencies(), snapshot);

        recordUnknownSdksSafely(request.getPlatform(), matchResult.getUnknownDependencies());

        AppAdsTxtProbeVO probeResult = executeProbeIfNeeded(request, matchResult.getDetectedSdks());
        ComplianceRuleEngine.EvaluationResult evalResult = ruleEngine.evaluate(
                request, matchResult.getDetectedSdks(), probeResult, snapshot, locale);
        ArtifactsBundleVO artifacts = artifactGenerator.generate(
                request, matchResult.getDetectedSdks(), snapshot);

        ScanReportVO report = buildReport(request, locale, snapshot, matchResult, probeResult, evalResult, artifacts);
        recordScanHistorySafely(request, report);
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

    private void recordScanHistorySafely(ScanRequestDTO request, ScanReportVO report) {
        try {
            ComplianceScanHistoryEntity history = new ComplianceScanHistoryEntity();
            history.setPlatform(report.getPlatform());
            history.setAppIdentifier(report.getAppIdentifier());
            history.setAppVersion(report.getAppVersion());
            history.setReleaseVersion(report.getReleaseVersion());
            history.setBlockerCount(report.getBlockerCount());
            history.setWarningCount(report.getWarningCount());
            history.setInfoCount(report.getInfoCount());
            history.setPassedRuleCount(report.getPassedRuleCount());
            history.setDetectedSdkCount(report.getDetectedSdks() == null ? 0 : report.getDetectedSdks().size());
            int score = Math.max(0, 100 - report.getBlockerCount() * 15 - report.getWarningCount() * 5);
            history.setComplianceScore(score);
            List<String> failedCodes = new ArrayList<String>();
            for (ComplianceFindingVO finding : report.getFindings()) {
                failedCodes.add(finding.getRuleCode());
            }
            history.setFailedRuleCodesJson(objectMapper.writeValueAsString(failedCodes));
            history.setTargetMarketsJson(objectMapper.writeValueAsString(request.getTargetMarkets()));
            history.setScannedAt(report.getScannedAt());
            scanHistoryMapper.insert(history);
        } catch (Exception ex) {
            log.debug("Skip scan history persistence for {}: {}", report.getAppIdentifier(), ex.getMessage());
        }
    }

    private AppAdsTxtProbeVO executeProbeIfNeeded(ScanRequestDTO request, List<DetectedSdkVO> detectedSdks) {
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
            ScanRequestDTO request,
            String locale,
            RuleEngineSnapshot snapshot,
            SdkFingerprintMatcher.MatchResult matchResult,
            AppAdsTxtProbeVO probeResult,
            ComplianceRuleEngine.EvaluationResult evalResult,
            ArtifactsBundleVO artifacts) {
        int blockers = 0;
        int warnings = 0;
        int infos = 0;
        for (ComplianceFindingVO finding : evalResult.getFindings()) {
            if (ComplianceEngineConstant.SEVERITY_BLOCKER.equals(finding.getSeverity())) {
                blockers++;
            } else if (ComplianceEngineConstant.SEVERITY_WARNING.equals(finding.getSeverity())) {
                warnings++;
            } else {
                infos++;
            }
        }
        ScanReportVO report = new ScanReportVO();
        report.setReleaseVersion(snapshot.getReleaseVersion());
        report.setPlatform(request.getPlatform());
        report.setAppIdentifier(request.getAppIdentifier());
        report.setAppVersion(request.getAppVersion());
        report.setLocale(locale);
        report.setScannedAt(Instant.now());
        report.setBlockerCount(blockers);
        report.setWarningCount(warnings);
        report.setInfoCount(infos);
        report.setPassedRuleCount(evalResult.getPassedChecks().size());
        report.setSkippedRuleCount(evalResult.getSkippedChecks().size());
        report.setDetectedSdks(matchResult.getDetectedSdks());
        report.setUnknownDependencies(matchResult.getUnknownDependencies());
        report.setFindings(evalResult.getFindings());
        report.setPassedChecks(evalResult.getPassedChecks());
        report.setSkippedChecks(evalResult.getSkippedChecks());
        report.setDomainProbe(probeResult);
        report.setArtifacts(artifacts);
        return report;
    }
}
