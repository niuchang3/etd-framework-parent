package org.etd.compliance.engine.core;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.entity.ComplianceRuleCategoryEntity;
import org.etd.compliance.engine.entity.ComplianceRuleDefinitionEntity;
import org.etd.compliance.engine.entity.ComplianceRuleI18nEntity;
import org.etd.compliance.engine.entity.ComplianceRuleReleaseEntity;
import org.etd.compliance.engine.entity.ComplianceSdkCatalogEntity;
import org.etd.compliance.engine.entity.ComplianceTrademarkCatalogEntity;
import org.etd.compliance.engine.mapper.ComplianceRuleCategoryMapper;
import org.etd.compliance.engine.mapper.ComplianceRuleDefinitionMapper;
import org.etd.compliance.engine.mapper.ComplianceRuleI18nMapper;
import org.etd.compliance.engine.mapper.ComplianceRuleReleaseMapper;
import org.etd.compliance.engine.mapper.ComplianceSdkCatalogMapper;
import org.etd.compliance.engine.mapper.ComplianceTrademarkCatalogMapper;
import org.etd.compliance.engine.model.RuleCategoryModel;
import org.etd.compliance.engine.model.RuleDefinitionModel;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.model.RuleI18nModel;
import org.etd.compliance.engine.model.SdkCatalogModel;
import org.etd.compliance.engine.model.TrademarkCatalogModel;
import org.etd.framework.common.core.constants.BasicConstant;
import org.springframework.stereotype.Component;

/** 规则引擎内存快照管理器，启动加载并支持零停机热刷新。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RuleEngineSnapshotManager {

    private static final TypeReference<Map<String, List<String>>> MAP_STRING_LIST_TYPE =
            new TypeReference<Map<String, List<String>>>() { };
    private static final TypeReference<Map<String, String>> MAP_STRING_TYPE =
            new TypeReference<Map<String, String>>() { };
    private static final TypeReference<List<String>> LIST_STRING_TYPE =
            new TypeReference<List<String>>() { };

    private final ComplianceRuleReleaseMapper releaseMapper;
    private final ComplianceSdkCatalogMapper sdkMapper;
    private final ComplianceRuleCategoryMapper categoryMapper;
    private final ComplianceRuleDefinitionMapper ruleMapper;
    private final ComplianceRuleI18nMapper i18nMapper;
    private final ComplianceTrademarkCatalogMapper trademarkMapper;
    private final ObjectMapper objectMapper;

    private final AtomicReference<RuleEngineSnapshot> snapshotRef = new AtomicReference<RuleEngineSnapshot>();

    @PostConstruct
    public void init() {
        reload();
    }

    /** 获取当前生效的内存快照；若尚未加载则即时触发一次加载。 */
    public RuleEngineSnapshot getSnapshot() {
        RuleEngineSnapshot current = snapshotRef.get();
        if (current == null) {
            return reload();
        }
        return current;
    }

    /** 从数据库全量重新加载 SDK 目录、规则定义与多语言文案并原子替换快照。 */
    public RuleEngineSnapshot reload() {
        String releaseVersion = loadPublishedReleaseVersion();
        List<SdkCatalogModel> sdks = loadSdks();
        Map<String, SdkCatalogModel> sdkByCode = indexSdksByCode(sdks);
        List<RuleCategoryModel> categories = loadCategories();
        List<RuleDefinitionModel> rules = loadRules();
        Map<Long, Map<String, RuleI18nModel>> i18nMap = loadI18nMap();
        List<TrademarkCatalogModel> trademarks = loadTrademarks();

        RuleEngineSnapshot snapshot = new RuleEngineSnapshot(
                releaseVersion, Instant.now(), sdks, sdkByCode, categories, rules, i18nMap, trademarks);
        snapshotRef.set(snapshot);
        log.info("Loaded compliance rule snapshot version={}, categories={}, sdks={}, rules={}, trademarks={}",
                releaseVersion, categories.size(), sdks.size(), rules.size(), trademarks.size());
        return snapshot;
    }

    private List<TrademarkCatalogModel> loadTrademarks() {
        LambdaQueryWrapper<ComplianceTrademarkCatalogEntity> query =
                new LambdaQueryWrapper<ComplianceTrademarkCatalogEntity>();
        query.eq(ComplianceTrademarkCatalogEntity::getDataStatus, BasicConstant.DataStatus.ENABLED_CODE);
        query.orderByAsc(ComplianceTrademarkCatalogEntity::getSort);
        query.orderByAsc(ComplianceTrademarkCatalogEntity::getId);
        List<ComplianceTrademarkCatalogEntity> entities = trademarkMapper.selectList(query);
        List<TrademarkCatalogModel> models = new ArrayList<TrademarkCatalogModel>(entities.size());
        for (ComplianceTrademarkCatalogEntity entity : entities) {
            models.add(toTrademarkModel(entity));
        }
        return models;
    }

    private TrademarkCatalogModel toTrademarkModel(ComplianceTrademarkCatalogEntity entity) {
        TrademarkCatalogModel model = new TrademarkCatalogModel();
        model.setId(entity.getId());
        model.setBrandCode(entity.getBrandCode());
        model.setBrandName(entity.getBrandName());
        model.setBrandCategory(entity.getBrandCategory());
        model.setAliases(readJson(entity.getAliasesJson(), LIST_STRING_TYPE, Collections.emptyList()));
        model.setOwnerEntity(entity.getOwnerEntity());
        model.setRiskLevel(entity.getRiskLevel());
        model.setMatchScope(entity.getMatchScope());
        model.setSourceCode(entity.getSourceCode());
        model.setSourceUrl(entity.getSourceUrl());
        model.setVerifiedAt(entity.getVerifiedAt());
        model.setSort(entity.getSort());
        return model;
    }

    private List<RuleCategoryModel> loadCategories() {
        LambdaQueryWrapper<ComplianceRuleCategoryEntity> query =
                new LambdaQueryWrapper<ComplianceRuleCategoryEntity>();
        query.eq(ComplianceRuleCategoryEntity::getDataStatus, BasicConstant.DataStatus.ENABLED_CODE);
        query.orderByAsc(ComplianceRuleCategoryEntity::getSort);
        List<ComplianceRuleCategoryEntity> entities = categoryMapper.selectList(query);
        List<RuleCategoryModel> models = new ArrayList<RuleCategoryModel>(entities.size());
        for (ComplianceRuleCategoryEntity entity : entities) {
            models.add(toCategoryModel(entity));
        }
        return models;
    }

    private RuleCategoryModel toCategoryModel(ComplianceRuleCategoryEntity entity) {
        RuleCategoryModel model = new RuleCategoryModel();
        model.setId(entity.getId());
        model.setCategoryCode(entity.getCategoryCode());
        model.setPlatformScope(entity.getPlatformScope());
        model.setNameZh(entity.getNameZh());
        model.setNameEn(entity.getNameEn());
        model.setDescriptionZh(entity.getDescriptionZh());
        model.setDescriptionEn(entity.getDescriptionEn());
        model.setSort(entity.getSort());
        return model;
    }

    private String loadPublishedReleaseVersion() {
        LambdaQueryWrapper<ComplianceRuleReleaseEntity> query = new LambdaQueryWrapper<ComplianceRuleReleaseEntity>();
        query.eq(ComplianceRuleReleaseEntity::getReleaseStatus, ComplianceEngineConstant.RELEASE_STATUS_PUBLISHED);
        query.eq(ComplianceRuleReleaseEntity::getDataStatus, BasicConstant.DataStatus.ENABLED_CODE);
        query.orderByDesc(ComplianceRuleReleaseEntity::getPublishedAt);
        query.last("limit 1");
        ComplianceRuleReleaseEntity release = releaseMapper.selectOne(query);
        if (release == null || release.getReleaseVersion() == null) {
            return "unreleased";
        }
        return release.getReleaseVersion();
    }

    private List<SdkCatalogModel> loadSdks() {
        LambdaQueryWrapper<ComplianceSdkCatalogEntity> query = new LambdaQueryWrapper<ComplianceSdkCatalogEntity>();
        query.eq(ComplianceSdkCatalogEntity::getDataStatus, BasicConstant.DataStatus.ENABLED_CODE);
        query.orderByAsc(ComplianceSdkCatalogEntity::getSort);
        List<ComplianceSdkCatalogEntity> entities = sdkMapper.selectList(query);
        List<SdkCatalogModel> models = new ArrayList<SdkCatalogModel>(entities.size());
        for (ComplianceSdkCatalogEntity entity : entities) {
            models.add(toSdkModel(entity));
        }
        return models;
    }

    private SdkCatalogModel toSdkModel(ComplianceSdkCatalogEntity entity) {
        SdkCatalogModel model = new SdkCatalogModel();
        model.setId(entity.getId());
        model.setSdkCode(entity.getSdkCode());
        model.setSdkName(entity.getSdkName());
        model.setSdkCategory(entity.getSdkCategory());
        model.setFingerprints(readJson(entity.getFingerprintsJson(), MAP_STRING_LIST_TYPE, Collections.emptyMap()));
        model.setMinCompliantVersion(readJson(entity.getMinCompliantVersionJson(), MAP_STRING_TYPE, Collections.emptyMap()));
        model.setAppAdsTxtDomain(entity.getAppAdsTxtDomain());
        model.setApplePrivacyManifest(readTree(entity.getApplePrivacyManifestJson()));
        model.setGoogleDataSafety(readTree(entity.getGoogleDataSafetyJson()));
        model.setSkadnetworkIds(readJson(entity.getSkadnetworkIdsJson(), LIST_STRING_TYPE, Collections.emptyList()));
        model.setOfficialDocUrl(entity.getOfficialDocUrl());
        model.setDataSafetyDocUrl(entity.getDataSafetyDocUrl());
        model.setSourceRepoUrl(entity.getSourceRepoUrl());
        model.setVerifiedAt(entity.getVerifiedAt());
        model.setSort(entity.getSort());
        return model;
    }

    private Map<String, SdkCatalogModel> indexSdksByCode(List<SdkCatalogModel> sdks) {
        Map<String, SdkCatalogModel> map = new LinkedHashMap<String, SdkCatalogModel>(sdks.size());
        for (SdkCatalogModel sdk : sdks) {
            map.put(sdk.getSdkCode(), sdk);
        }
        return map;
    }

    private List<RuleDefinitionModel> loadRules() {
        LambdaQueryWrapper<ComplianceRuleDefinitionEntity> query =
                new LambdaQueryWrapper<ComplianceRuleDefinitionEntity>();
        query.eq(ComplianceRuleDefinitionEntity::getDataStatus, BasicConstant.DataStatus.ENABLED_CODE);
        query.orderByAsc(ComplianceRuleDefinitionEntity::getSort);
        List<ComplianceRuleDefinitionEntity> entities = ruleMapper.selectList(query);
        List<RuleDefinitionModel> models = new ArrayList<RuleDefinitionModel>(entities.size());
        for (ComplianceRuleDefinitionEntity entity : entities) {
            models.add(toRuleModel(entity));
        }
        return models;
    }

    private RuleDefinitionModel toRuleModel(ComplianceRuleDefinitionEntity entity) {
        RuleDefinitionModel model = new RuleDefinitionModel();
        model.setId(entity.getId());
        model.setRuleCode(entity.getRuleCode());
        model.setSeoSlug(entity.getSeoSlug());
        model.setPillar(entity.getPillar());
        model.setPlatform(entity.getPlatform());
        model.setSeverity(entity.getSeverity());
        model.setGuidelineRef(entity.getGuidelineRef());
        model.setOfficialDocUrl(entity.getOfficialDocUrl());
        model.setEvaluatorType(entity.getEvaluatorType());
        model.setCondition(readTree(entity.getConditionJson()));
        model.setTargetMarkets(readJson(entity.getTargetMarketsJson(), LIST_STRING_TYPE,
                Collections.singletonList(ComplianceEngineConstant.MARKET_GLOBAL)));
        model.setFreePreview(Boolean.TRUE.equals(entity.getIsFreePreview()));
        model.setSort(entity.getSort());
        return model;
    }

    private Map<Long, Map<String, RuleI18nModel>> loadI18nMap() {
        LambdaQueryWrapper<ComplianceRuleI18nEntity> query = new LambdaQueryWrapper<ComplianceRuleI18nEntity>();
        query.eq(ComplianceRuleI18nEntity::getDataStatus, BasicConstant.DataStatus.ENABLED_CODE);
        List<ComplianceRuleI18nEntity> entities = i18nMapper.selectList(query);
        Map<Long, Map<String, RuleI18nModel>> grouped = new HashMap<Long, Map<String, RuleI18nModel>>();
        for (ComplianceRuleI18nEntity entity : entities) {
            RuleI18nModel model = toI18nModel(entity);
            Map<String, RuleI18nModel> localeMap = grouped.get(entity.getRuleId());
            if (localeMap == null) {
                localeMap = new HashMap<String, RuleI18nModel>();
                grouped.put(entity.getRuleId(), localeMap);
            }
            localeMap.put(entity.getLocale().toLowerCase(), model);
        }
        return grouped;
    }

    private RuleI18nModel toI18nModel(ComplianceRuleI18nEntity entity) {
        RuleI18nModel model = new RuleI18nModel();
        model.setRuleId(entity.getRuleId());
        model.setLocale(entity.getLocale());
        model.setTitle(entity.getTitle());
        model.setSummary(entity.getSummary());
        model.setRemediationStepsMd(entity.getRemediationStepsMd());
        model.setAppealHint(entity.getAppealHint());
        return model;
    }

    private <T> T readJson(String raw, TypeReference<T> typeRef, T defaultValue) {
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        try {
            return objectMapper.readValue(raw, typeRef);
        } catch (Exception ex) {
            log.warn("Failed to parse rule metadata JSON, fallback to default: {}", ex.getMessage());
            return defaultValue;
        }
    }

    private JsonNode readTree(String raw) {
        if (raw == null || raw.isBlank()) {
            return objectMapper.createObjectNode();
        }
        try {
            return objectMapper.readTree(raw);
        } catch (Exception ex) {
            log.warn("Failed to parse JSON tree: {}", ex.getMessage());
            return objectMapper.createObjectNode();
        }
    }
}
