package org.etd.compliance.engine.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.controller.vo.ComplianceCatalogVO;
import org.etd.compliance.engine.controller.vo.PolicyLibraryVO;
import org.etd.compliance.engine.controller.vo.RuleCatalogVO;
import org.etd.compliance.engine.controller.vo.RuleCategoryGroupVO;
import org.etd.compliance.engine.controller.vo.SdkLibraryVO;
import org.etd.compliance.engine.converter.PolicyLibraryConverter;
import org.etd.compliance.engine.core.RuleEngineSnapshotManager;
import org.etd.compliance.engine.core.SdkFingerprintMatcher;
import org.etd.compliance.engine.core.SdkRuleReference;
import org.etd.compliance.engine.model.RuleCategoryModel;
import org.etd.compliance.engine.model.RuleDefinitionModel;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.model.RuleI18nModel;
import org.etd.compliance.engine.model.SdkCatalogModel;
import org.springframework.stereotype.Service;

/** 合规检测项全景目录治理服务：按数据库分类元数据与平台维度聚合下发检测项。 */
@Service
@RequiredArgsConstructor
public class ComplianceCatalogService {

    private final RuleEngineSnapshotManager snapshotManager;
    private final SdkFingerprintMatcher fingerprintMatcher;

    /** 以条件字段的类型解析显式模块和分类引用，避免按规则文案猜测。 */
    public SdkLibraryVO buildSdkLibrary() {
        RuleEngineSnapshot snapshot = snapshotManager.getSnapshot();
        Map<String, List<String>> refs = new LinkedHashMap<>();
        for (SdkCatalogModel module : snapshot.getSdks()) {
            List<String> codes = new ArrayList<>();
            for (RuleDefinitionModel rule : snapshot.getRules()) {
                if (SdkRuleReference.referencesModule(rule.getCondition(), module)) {
                    codes.add(rule.getRuleCode());
                }
            }
            refs.put(module.getSdkCode(), codes);
        }
        List<String> covered = fingerprintMatcher.coveredAppleModules(snapshot);
        return new SdkLibraryVO(snapshot.getReleaseVersion(), snapshot.getSnapshotHash(), snapshot.getSdks(),
                refs, snapshot.getAppleList(), covered);
    }

    /** 从同一次快照读取条款和规则，避免刷新期间跨版本混用。 */
    public PolicyLibraryVO buildPolicyLibrary(String locale, String version) {
        RuleEngineSnapshot snapshot = version == null ? snapshotManager.getSnapshot() : snapshotManager.readPublished(version);
        List<PolicyLibraryVO.RuleReference> references = new ArrayList<>();
        for (RuleDefinitionModel rule : snapshot.getRules()) {
            RuleI18nModel text = snapshot.resolveI18n(rule.getId(), locale);
            PolicyLibraryVO.RuleReference item = PolicyLibraryConverter.INSTANCE.toReference(rule, text.getTitle());
            references.add(item);
        }
        return new PolicyLibraryVO(snapshot.getReleaseVersion(), snapshot.getSnapshotHash(), snapshot.getExecutorVersion(),
                snapshot.getPolicies(), references);
    }

    /** 构建按平台统计与按数据库场景分类分组的合规检测能力目录。 */
    public ComplianceCatalogVO buildCatalog(String platformFilter, String locale) {
        RuleEngineSnapshot snapshot = snapshotManager.getSnapshot();
        String normalizedFilter = normalizeFilter(platformFilter);

        ComplianceCatalogVO catalog = new ComplianceCatalogVO();
        catalog.setReleaseVersion(snapshot.getReleaseVersion());
        catalog.setLocale(locale);
        catalog.setPlatformFilter(normalizedFilter);
        fillPlatformCounts(catalog, snapshot.getRules());

        Map<String, RuleCategoryGroupVO> groupMap = initCategoryGroups(snapshot.getCategories(), locale);
        for (RuleDefinitionModel rule : snapshot.getRules()) {
            if (!matchesPlatformFilter(rule.getPlatform(), normalizedFilter)) {
                continue;
            }
            RuleCategoryGroupVO group = resolveOrCreateGroup(groupMap, rule.getPillar());
            RuleCatalogVO item = toRuleCatalogVO(rule, snapshot, locale);
            appendRuleToGroup(group, item);
        }

        List<RuleCategoryGroupVO> nonEmptyGroups = new ArrayList<RuleCategoryGroupVO>();
        for (RuleCategoryGroupVO group : groupMap.values()) {
            if (group.getTotalCount() > 0) {
                nonEmptyGroups.add(group);
            }
        }
        catalog.setCategories(nonEmptyGroups);
        return catalog;
    }

    private void fillPlatformCounts(ComplianceCatalogVO catalog, List<RuleDefinitionModel> rules) {
        int iosOnly = 0;
        int androidOnly = 0;
        int bothCount = 0;
        for (RuleDefinitionModel rule : rules) {
            String plat = rule.getPlatform();
            if (ComplianceEngineConstant.PLATFORM_IOS.equalsIgnoreCase(plat)) {
                iosOnly++;
            } else if (ComplianceEngineConstant.PLATFORM_ANDROID.equalsIgnoreCase(plat)) {
                androidOnly++;
            } else {
                bothCount++;
            }
        }
        catalog.setTotalRuleCount(rules.size());
        catalog.setIosOnlyCount(iosOnly);
        catalog.setAndroidOnlyCount(androidOnly);
        catalog.setBothPlatformCount(bothCount);
        catalog.setIosApplicableCount(iosOnly + bothCount);
        catalog.setAndroidApplicableCount(androidOnly + bothCount);
    }

    private Map<String, RuleCategoryGroupVO> initCategoryGroups(
            List<RuleCategoryModel> categories, String locale) {
        Map<String, RuleCategoryGroupVO> map = new LinkedHashMap<String, RuleCategoryGroupVO>();
        for (RuleCategoryModel cat : categories) {
            RuleCategoryGroupVO vo = new RuleCategoryGroupVO();
            vo.setCategoryCode(cat.getCategoryCode());
            vo.setPlatformScope(cat.getPlatformScope());
            vo.setName(cat.resolveName(locale));
            vo.setDescription(cat.resolveDescription(locale));
            vo.setSort(cat.getSort());
            map.put(cat.getCategoryCode(), vo);
        }
        return map;
    }

    private RuleCategoryGroupVO resolveOrCreateGroup(
            Map<String, RuleCategoryGroupVO> groupMap, String pillarCode) {
        RuleCategoryGroupVO existing = groupMap.get(pillarCode);
        if (existing != null) {
            return existing;
        }
        RuleCategoryGroupVO created = new RuleCategoryGroupVO();
        created.setCategoryCode(pillarCode);
        created.setPlatformScope(ComplianceEngineConstant.PLATFORM_BOTH);
        created.setName(pillarCode);
        created.setDescription("");
        created.setSort(999);
        groupMap.put(pillarCode, created);
        return created;
    }

    private void appendRuleToGroup(RuleCategoryGroupVO group, RuleCatalogVO item) {
        group.getRules().add(item);
        group.setTotalCount(group.getTotalCount() + 1);
        if (ComplianceEngineConstant.SEVERITY_BLOCKER.equals(item.getSeverity())) {
            group.setBlockerCount(group.getBlockerCount() + 1);
        } else if (ComplianceEngineConstant.SEVERITY_WARNING.equals(item.getSeverity())) {
            group.setWarningCount(group.getWarningCount() + 1);
        }
        String plat = item.getPlatform();
        if (ComplianceEngineConstant.PLATFORM_IOS.equalsIgnoreCase(plat)
                || ComplianceEngineConstant.PLATFORM_BOTH.equalsIgnoreCase(plat)) {
            group.setIosCount(group.getIosCount() + 1);
        }
        if (ComplianceEngineConstant.PLATFORM_ANDROID.equalsIgnoreCase(plat)
                || ComplianceEngineConstant.PLATFORM_BOTH.equalsIgnoreCase(plat)) {
            group.setAndroidCount(group.getAndroidCount() + 1);
        }
    }

    private boolean matchesPlatformFilter(String rulePlatform, String filter) {
        if ("all".equals(filter)) {
            return true;
        }
        if ("ios".equals(filter)) {
            return ComplianceEngineConstant.PLATFORM_IOS.equalsIgnoreCase(rulePlatform)
                    || ComplianceEngineConstant.PLATFORM_BOTH.equalsIgnoreCase(rulePlatform);
        }
        if ("android".equals(filter)) {
            return ComplianceEngineConstant.PLATFORM_ANDROID.equalsIgnoreCase(rulePlatform)
                    || ComplianceEngineConstant.PLATFORM_BOTH.equalsIgnoreCase(rulePlatform);
        }
        if ("ios_only".equals(filter)) {
            return ComplianceEngineConstant.PLATFORM_IOS.equalsIgnoreCase(rulePlatform);
        }
        if ("android_only".equals(filter)) {
            return ComplianceEngineConstant.PLATFORM_ANDROID.equalsIgnoreCase(rulePlatform);
        }
        if ("both".equals(filter)) {
            return ComplianceEngineConstant.PLATFORM_BOTH.equalsIgnoreCase(rulePlatform);
        }
        return true;
    }

    private String normalizeFilter(String platformFilter) {
        if (platformFilter == null || platformFilter.isBlank()) {
            return "all";
        }
        return platformFilter.trim().toLowerCase(Locale.ROOT);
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
}
