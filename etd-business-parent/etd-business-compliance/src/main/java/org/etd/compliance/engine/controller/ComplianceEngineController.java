package org.etd.compliance.engine.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.etd.framework.starter.client.core.permission.annotation.Permission;
import jakarta.validation.Valid;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.etd.common.permission.constant.CompliancePermissionCode;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.controller.dto.ProbeDomainRequestDTO;
import org.etd.compliance.engine.controller.dto.ScanRequestDTO;
import org.etd.compliance.engine.controller.vo.AppAdsTxtProbeVO;
import org.etd.compliance.engine.controller.vo.ComplianceCatalogVO;
import org.etd.compliance.engine.controller.vo.EngineStatusVO;
import org.etd.compliance.engine.controller.vo.PolicyLibraryVO;
import org.etd.compliance.engine.controller.vo.RuleCatalogVO;
import org.etd.compliance.engine.controller.vo.RuleValidationVO;
import org.etd.compliance.engine.controller.vo.ScanReportVO;
import org.etd.compliance.engine.controller.vo.SdkLibraryVO;
import org.etd.compliance.engine.controller.vo.TrademarkSyncResultVO;
import org.etd.compliance.engine.core.DomainComplianceProber;
import org.etd.compliance.engine.core.RuleEngineSnapshotManager;
import org.etd.compliance.engine.entity.ComplianceScanHistoryEntity;
import org.etd.compliance.engine.entity.ComplianceTrademarkCatalogEntity;
import org.etd.compliance.engine.entity.ComplianceUnknownSdkStatEntity;
import org.etd.compliance.engine.mapper.ComplianceUnknownSdkStatMapper;
import org.etd.compliance.engine.model.HistoricalCheck;
import org.etd.compliance.engine.model.RuleDefinitionModel;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.model.RuleI18nModel;
import org.etd.compliance.engine.service.ComplianceCatalogService;
import org.etd.compliance.engine.service.ComplianceScanService;
import org.etd.compliance.engine.service.TrademarkCatalogSyncService;
import org.etd.framework.common.core.constants.PermissionAction;
import org.etd.framework.common.core.model.ResultModel;
import org.etd.framework.starter.log.annotation.AutoLog;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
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
    @AutoLog("查询合规引擎生效状态")
    @GetMapping("/engine/status")
    public ResultModel<EngineStatusVO> status() {
        RuleEngineSnapshot snapshot = snapshotManager.getSnapshot();
        return ResultModel.success(toStatusVO(snapshot));
    }

    /** 只读校验工作目录，不修改任何已封存版本。 */
    @Permission(action = PermissionAction.READ)
    @AutoLog("校验合规规则配置")
    @PostMapping("/engine/validate")
    public ResultModel<RuleValidationVO> validateRules() {
        RuleEngineSnapshotManager.Inspection inspection = snapshotManager.validate();
        return validationResponse(inspection);
    }

    /** 仅从当前已发布的完整快照同步节点。 */
    @AutoLog("同步本节点已发布规则快照")
    @PostMapping("/engine/reload")
    public ResultModel<RuleValidationVO> reload() {
        RuleEngineSnapshotManager.Inspection inspection = snapshotManager.reload();
        return validationResponse(inspection);
    }

    private ResultModel<RuleValidationVO> validationResponse(RuleEngineSnapshotManager.Inspection inspection) {
        EngineStatusVO active = toStatusVO(inspection.active());
        RuleValidationVO response = new RuleValidationVO(inspection.applied(), active, inspection.validation());
        return ResultModel.success(response);
    }

    /** 查询当前节点已发布的 SDK 模块、依据与规则引用。 */
    @GetMapping("/sdks")
    @AutoLog("查询 SDK 知识库")
    public ResultModel<SdkLibraryVO> listSdks() {
        SdkLibraryVO library = catalogService.buildSdkLibrary();
        return ResultModel.success(library);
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

    /**
     * 查询扫描时保存的逐条结论，不使用当前规则重新计算。
     * @param id 历史记录标识
     * @param version 扫描时的发布版本，防止混淆内容相同的不同发布
     * @param hash 扫描时保存的完整内容摘要
     * @return 当时的逐规则结论与证据引用，摘要不匹配时拒绝返回
     */
    @AutoLog("查询历史扫描逐条结论")
    @GetMapping("/scans/history/{id}/statuses")
    public ResultModel<Map<String, HistoricalCheck>> statuses(
            @PathVariable Long id, @RequestParam String version, @RequestParam String hash) {
        Map<String, HistoricalCheck> statuses = scanService.readStatuses(id, version, hash);
        return ResultModel.success(statuses);
    }

    /** 查询合规扫描历史记录与复查趋势（支持按包名筛选）。 */
    @AutoLog("查询合规扫描历史")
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

    /**
     * 按快照查询官方政策及规则引用，历史查询失败时禁止替换为最新版本。
     * @param version 指定已发布版本，省略则取当前节点快照
     * @param acceptLanguage 规则标题首选语言，政策摘要按库中原文返回
     * @return 同一发布版本的政策依据链和规则目录，规则参考链接不代表正式关联
     * @throws IllegalStateException 规则快照尚未就绪
     */
    @AutoLog("查询官方政策库和规则依据")
    @GetMapping("/policies")
    public ResultModel<PolicyLibraryVO> getPolicyLibrary(
            @RequestParam(required = false) String version,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage) {
        String locale = resolveLocale(acceptLanguage);
        PolicyLibraryVO library = catalogService.buildPolicyLibrary(locale, version);
        return ResultModel.success(library);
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
        vo.setSnapshotHash(snapshot.getSnapshotHash());
        vo.setExecutorVersion(snapshot.getExecutorVersion());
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
        vo.setPolicyCheckpointCodes(snapshot.getCheckpointCodeListByRule(rule.getRuleCode()));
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
