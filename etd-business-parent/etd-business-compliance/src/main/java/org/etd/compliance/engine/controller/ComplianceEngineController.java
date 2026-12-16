package org.etd.compliance.engine.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.etd.framework.starter.client.core.permission.annotation.Permission;
import jakarta.validation.Valid;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.etd.common.permission.constant.CompliancePermissionCode;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.controller.dto.ProbeDomainRequestDTO;
import org.etd.compliance.engine.controller.dto.ScanRequestDTO;
import org.etd.compliance.engine.controller.vo.AppAdsTxtProbeVO;
import org.etd.compliance.engine.controller.vo.ComplianceCatalogVO;
import org.etd.compliance.engine.controller.vo.EngineStatusVO;
import org.etd.compliance.engine.controller.vo.PolicySourceCheckResultVO;
import org.etd.compliance.engine.controller.vo.RuleCatalogVO;
import org.etd.compliance.engine.controller.vo.ScanReportVO;
import org.etd.compliance.engine.controller.vo.TrademarkSyncResultVO;
import org.etd.compliance.engine.core.DomainComplianceProber;
import org.etd.compliance.engine.core.RuleEngineSnapshotManager;
import org.etd.compliance.engine.entity.CompliancePolicySourceEntity;
import org.etd.compliance.engine.entity.ComplianceScanHistoryEntity;
import org.etd.compliance.engine.entity.ComplianceTrademarkCatalogEntity;
import org.etd.compliance.engine.entity.ComplianceUnknownSdkStatEntity;
import org.etd.compliance.engine.mapper.ComplianceUnknownSdkStatMapper;
import org.etd.compliance.engine.model.RuleDefinitionModel;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.model.RuleI18nModel;
import org.etd.compliance.engine.model.SdkCatalogModel;
import org.etd.compliance.engine.service.ComplianceCatalogService;
import org.etd.compliance.engine.service.ComplianceScanService;
import org.etd.compliance.engine.service.PolicySourceMonitorService;
import org.etd.compliance.engine.service.TrademarkCatalogSyncService;
import org.etd.framework.common.core.model.ResultModel;
import org.etd.framework.starter.log.annotation.AutoLog;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 合规扫描发动机核心 REST API（支持 C 端扫描与 etd-admin-ui 后台测试工作台）。 */
@Permission(CompliancePermissionCode.COMPLIANCE_ENGINE)
@RestController
@Validated
@RequiredArgsConstructor
@RequestMapping("/v1/compliance")
public class ComplianceEngineController {

    private final ComplianceScanService scanService;
    private final ComplianceCatalogService catalogService;
    private final DomainComplianceProber domainProber;
    private final RuleEngineSnapshotManager snapshotManager;
    private final ComplianceUnknownSdkStatMapper unknownSdkStatMapper;
    private final PolicySourceMonitorService policySourceMonitorService;
    private final TrademarkCatalogSyncService trademarkCatalogSyncService;

    /** 执行一次完整合规预检扫描并返回 4 支柱诊断报告与交付物。 */
    @AutoLog("执行合规预检扫描")
    @PostMapping("/scans")
    public ResultModel<ScanReportVO> scan(
            @Valid @RequestBody ScanRequestDTO request,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage) {
        String locale = resolveLocale(acceptLanguage);
        ScanReportVO report = scanService.scan(request, locale);
        return ResultModel.success(report);
    }

    /** 独立在线探测官网 app-ads.txt 与 robots.txt 拦截状态。 */
    @AutoLog("在线探测 app-ads.txt")
    @PostMapping("/probes/app-ads-txt")
    public ResultModel<AppAdsTxtProbeVO> probeAppAdsTxt(@Valid @RequestBody ProbeDomainRequestDTO request) {
        AppAdsTxtProbeVO probe = domainProber.probeAppAdsTxt(request.getDomain(), request.getExpectedAdDomains());
        return ResultModel.success(probe);
    }

    /** 查询当前生效的规则发动机状态与版本号。 */
    @GetMapping("/engine/status")
    public ResultModel<EngineStatusVO> status() {
        RuleEngineSnapshot snapshot = snapshotManager.getSnapshot();
        return ResultModel.success(toStatusVO(snapshot));
    }

    /** 触发规则引擎内存快照热刷新（零停机加载最新数据库规则与 SDK 目录）。 */
    @AutoLog("热刷新合规规则引擎快照")
    @PostMapping("/engine/reload")
    public ResultModel<EngineStatusVO> reload() {
        RuleEngineSnapshot snapshot = snapshotManager.reload();
        return ResultModel.success(toStatusVO(snapshot));
    }

    /** 查询已加载的第三方 SDK 指纹目录。 */
    @GetMapping("/sdks")
    public ResultModel<List<SdkCatalogModel>> listSdks() {
        RuleEngineSnapshot snapshot = snapshotManager.getSnapshot();
        return ResultModel.success(snapshot.getSdks());
    }

    /** 查询由数据库场景分类治理表驱动的检测能力全景目录（支持按平台筛选与多语言）。 */
    @GetMapping("/catalog")
    public ResultModel<ComplianceCatalogVO> getCatalog(
            @RequestParam(defaultValue = "all") String platform,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage) {
        String locale = resolveLocale(acceptLanguage);
        ComplianceCatalogVO catalog = catalogService.buildCatalog(platform, locale);
        return ResultModel.success(catalog);
    }

    /** 查询已加载的 4 大支柱校验规则目录（按请求语言返回文案）。 */
    @GetMapping("/rules")
    public ResultModel<List<RuleCatalogVO>> listRules(
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage) {
        String locale = resolveLocale(acceptLanguage);
        RuleEngineSnapshot snapshot = snapshotManager.getSnapshot();
        List<RuleCatalogVO> list = new ArrayList<RuleCatalogVO>(snapshot.getRules().size());
        for (RuleDefinitionModel rule : snapshot.getRules()) {
            list.add(toRuleCatalogVO(rule, snapshot, locale));
        }
        return ResultModel.success(list);
    }

    /** 查询扫描中高频出现的未知 SDK 统计列表（按命中次数倒序）。 */
    @GetMapping("/unknown-sdks")
    public ResultModel<List<ComplianceUnknownSdkStatEntity>> listUnknownSdks(
            @RequestParam(defaultValue = "50") int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 200));
        LambdaQueryWrapper<ComplianceUnknownSdkStatEntity> query =
                new LambdaQueryWrapper<ComplianceUnknownSdkStatEntity>();
        query.orderByDesc(ComplianceUnknownSdkStatEntity::getHitCount);
        query.last("limit " + safeLimit);
        List<ComplianceUnknownSdkStatEntity> list = unknownSdkStatMapper.selectList(query);
        return ResultModel.success(list);
    }

    /** 查询合规扫描历史记录与复查趋势（支持按包名筛选）。 */
    @GetMapping("/scans/history")
    public ResultModel<List<ComplianceScanHistoryEntity>> listScanHistory(
            @RequestParam(required = false) String appIdentifier,
            @RequestParam(defaultValue = "50") int limit) {
        List<ComplianceScanHistoryEntity> history = scanService.listScanHistory(appIdentifier, limit);
        return ResultModel.success(history);
    }

    /** 账号级存量应用连坐风险巡检：筛出长期未复扫或存在阻断风险的存量应用。 */
    @GetMapping("/scans/stale-apps")
    public ResultModel<List<ComplianceScanHistoryEntity>> listStalePortfolioApps(
            @RequestParam(defaultValue = "90") int staleDays) {
        List<ComplianceScanHistoryEntity> riskyApps = scanService.listStalePortfolioApps(staleDays);
        return ResultModel.success(riskyApps);
    }

    /** 查询全部官方政策监控源状态。 */
    @GetMapping("/policy-sources")
    public ResultModel<List<CompliancePolicySourceEntity>> listPolicySources() {
        List<CompliancePolicySourceEntity> sources = policySourceMonitorService.listPolicySources();
        return ResultModel.success(sources);
    }

    /** 手动触发全部官方政策源即时巡检与 SHA-256 变更比对。 */
    @AutoLog("巡检官方政策变更源")
    @PostMapping("/policy-sources/check")
    public ResultModel<List<PolicySourceCheckResultVO>> checkPolicySources() {
        List<PolicySourceCheckResultVO> results = policySourceMonitorService.checkAllSources();
        return ResultModel.success(results);
    }

    /** 查询数据库中的第三方品牌与商标风控目录（支持按分类或数据源过滤）。 */
    @GetMapping("/trademarks")
    public ResultModel<List<ComplianceTrademarkCatalogEntity>> listTrademarks(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String sourceCode) {
        List<ComplianceTrademarkCatalogEntity> list =
                trademarkCatalogSyncService.listTrademarks(category, sourceCode);
        return ResultModel.success(list);
    }

    /** 触发从 Simple Icons 开源数据源同步品牌词库至数据库并热刷新引擎快照。 */
    @AutoLog("同步开源商标词库")
    @PostMapping("/trademarks/sync/simple-icons")
    public ResultModel<TrademarkSyncResultVO> syncSimpleIconsTrademarks() {
        TrademarkSyncResultVO result = trademarkCatalogSyncService.syncFromSimpleIcons();
        return ResultModel.success(result);
    }

    private EngineStatusVO toStatusVO(RuleEngineSnapshot snapshot) {
        EngineStatusVO vo = new EngineStatusVO();
        vo.setReleaseVersion(snapshot.getReleaseVersion());
        vo.setLoadedAt(snapshot.getLoadedAt());
        vo.setSdkCount(snapshot.getSdks().size());
        vo.setRuleCount(snapshot.getRules().size());
        vo.setTrademarkCount(snapshot.getTrademarks().size());
        return vo;
    }

    private RuleCatalogVO toRuleCatalogVO(
            RuleDefinitionModel rule, RuleEngineSnapshot snapshot, String locale) {
        RuleCatalogVO vo = new RuleCatalogVO();
        vo.setId(rule.getId());
        vo.setRuleCode(rule.getRuleCode());
        vo.setSeoSlug(rule.getSeoSlug());
        vo.setPillar(rule.getPillar());
        vo.setPlatform(rule.getPlatform());
        vo.setSeverity(rule.getSeverity());
        vo.setGuidelineRef(rule.getGuidelineRef());
        vo.setOfficialDocUrl(rule.getOfficialDocUrl());
        vo.setEvaluatorType(rule.getEvaluatorType());
        vo.setTargetMarkets(rule.getTargetMarkets());
        vo.setFreePreview(rule.getFreePreview());
        RuleI18nModel i18n = snapshot.resolveI18n(rule.getId(), locale);
        if (i18n != null) {
            vo.setTitle(i18n.getTitle());
            vo.setSummary(i18n.getSummary());
            vo.setRemediationStepsMd(i18n.getRemediationStepsMd());
        }
        return vo;
    }

    private String resolveLocale(String acceptLanguage) {
        if (acceptLanguage == null || acceptLanguage.isBlank()) {
            return ComplianceEngineConstant.LOCALE_DEFAULT;
        }
        String first = acceptLanguage.split(",")[0].trim();
        return first.isEmpty() ? ComplianceEngineConstant.LOCALE_DEFAULT : first;
    }
}
