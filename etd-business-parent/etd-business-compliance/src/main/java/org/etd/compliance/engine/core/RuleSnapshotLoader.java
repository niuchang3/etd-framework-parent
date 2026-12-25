package org.etd.compliance.engine.core;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.constant.RuleReleaseStatus;
import org.etd.compliance.engine.entity.ComplianceRuleCategoryEntity;
import org.etd.compliance.engine.entity.ComplianceRuleDefinitionEntity;
import org.etd.compliance.engine.entity.ComplianceRuleI18nEntity;
import org.etd.compliance.engine.entity.ComplianceRuleReleaseEntity;
import org.etd.compliance.engine.entity.ComplianceTrademarkCatalogEntity;
import org.etd.compliance.engine.mapper.ComplianceRuleReleaseMapper;
import org.etd.compliance.engine.model.AppleSdkList;
import org.etd.compliance.engine.model.PolicyLibrary;
import org.etd.compliance.engine.model.RuleArchive;
import org.etd.compliance.engine.model.RuleCategoryModel;
import org.etd.compliance.engine.model.RuleDefinitionModel;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.model.RuleI18nModel;
import org.etd.compliance.engine.model.SdkCatalogModel;
import org.etd.compliance.engine.model.TrademarkCatalogModel;
import org.etd.framework.common.core.exception.ApiRuntimeException;
import org.springframework.stereotype.Component;

/** 工作目录和各次封存使用同一解析路径，生效加载永不回读工作表。 */
@Component
@RequiredArgsConstructor
public class RuleSnapshotLoader {

    private final ComplianceRuleReleaseMapper releaseMapper;
    private final ObjectMapper objectMapper = createArchiveMapper();

    private static ObjectMapper createArchiveMapper() {
        JavaTimeModule time = new JavaTimeModule();
        return JsonMapper.builder().addModule(time)
                .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .enable(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES).build();
    }

    /** 仅在冷启动及同步节点时读取全局唯一已发布版本。 */
    public RuleEngineSnapshot load() {
        ComplianceRuleReleaseEntity release = releaseMapper.selectActive();
        if (release == null || !RuleReleaseStatus.PUBLISHED.matches(release.getReleaseStatus())) {
            throw new RuleLoadException("release", "releaseVersion", "缺少已发布的有效规则版本");
        }
        if (release.getPublishedAt() == null || release.getPublishedAt().isAfter(Instant.now())) {
            throw new RuleLoadException("release", "publishedAt", "发布时间缺失或尚未到达");
        }
        return decode(release, true);
    }

    /** 只读历史解析不执行规则，也不允许读取尚未发布的草稿。 */
    RuleEngineSnapshot readPublished(String version) {
        ComplianceRuleReleaseEntity release = releaseMapper.selectByVersion(version);
        if (release == null || !RuleReleaseStatus.PUBLISHED.matches(release.getReleaseStatus())
                && !RuleReleaseStatus.RETIRED.matches(release.getReleaseStatus())) {
            throw new ApiRuntimeException("未找到已发布的历史快照");
        }
        try {
            return decode(release, false);
        } catch (RuleLoadException ex) {
            throw new ApiRuntimeException(ex.getMessage());
        }
    }

    /** 只读预检始终查看工作表，不能安装未发布内容。 */
    RuleEngineSnapshot loadWorking() {
        String json = releaseMapper.capture();
        return parse(ComplianceEngineConstant.WORKING_VERSION, digest(json), json, true, ComplianceEngineConstant.EXECUTOR_VERSION);
    }

    /** 验证快照完整性。历史只读查询不运行旧执行器。 */
    public RuleEngineSnapshot decode(ComplianceRuleReleaseEntity release, boolean execute) {
        String hash = digest(release.getSnapshotJson());
        if (!hash.equals(release.getSnapshotHash())) {
            throw new RuleLoadException(release.getReleaseVersion(), "snapshotHash", "封存内容摘要不匹配");
        }
        if (execute && !ComplianceEngineConstant.EXECUTOR_VERSION.equals(release.getExecutorVersion())) {
            throw new RuleLoadException(release.getReleaseVersion(), "executorVersion", "执行器版本不匹配，禁止激活");
        }
        RuleEngineSnapshot snapshot = parse(release.getReleaseVersion(), hash, release.getSnapshotJson(),
                execute, release.getExecutorVersion());
        if (!snapshot.getExecutorVersion().equals(release.getExecutorVersion())) {
            throw new RuleLoadException(release.getReleaseVersion(), "executorVersion", "快照与发布记录执行器不一致");
        }
        return snapshot;
    }

    /** 按 PostgreSQL 视图原始 UTF-8 字节计算内容标识，不重新序列化。 */
    public static String digest(String json) {
        if (json == null || json.isBlank()) {
            throw new RuleLoadException("release", "snapshotJson", "缺少快照正文");
        }
        try {
            MessageDigest algorithm = MessageDigest.getInstance("SHA-256");
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            byte[] hash = algorithm.digest(bytes);
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private RuleArchive readArchive(String version, String json, boolean execute, String executor) {
        try {
            ObjectReader reader = objectMapper.readerFor(RuleArchive.class)
                    .with(DeserializationFeature.FAIL_ON_NULL_CREATOR_PROPERTIES);
            if (!execute && !ComplianceEngineConstant.EXECUTOR_VERSION.equals(executor)) {
                // 旧封存只投影规则和政策，不要求包含后续新增的目录区段。
                reader = reader.without(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
                        .without(DeserializationFeature.FAIL_ON_NULL_CREATOR_PROPERTIES);
            }
            return reader.readValue(json);
        } catch (JsonProcessingException ex) {
            throw new RuleLoadException(version, "snapshotJson", "快照结构不完整或格式错误");
        }
    }

    private RuleEngineSnapshot parse(String version, String hash, String json, boolean execute, String executor) {
        RuleArchive archive = readArchive(version, json, execute, executor);
        if (archive == null || archive.executorVersion() == null
                || execute && !ComplianceEngineConstant.EXECUTOR_VERSION.equals(archive.executorVersion())) {
            throw new RuleLoadException(version, "executorVersion", "执行器版本不匹配，禁止激活");
        }
        // 旧执行器仅允许查阅当时的规则和政策，差异页直接比较封存原文。
        AppleSdkList appleList = null;
        List<SdkCatalogModel> sdks = List.of();
        if (ComplianceEngineConstant.EXECUTOR_VERSION.equals(archive.executorVersion())) {
            sdks = loadSdks(archive.sdks());
            if (archive.appleLists().size() != 1 || archive.appleLists().getFirst() == null) {
                throw new RuleLoadException(version, "appleLists", "工作目录必须有且仅有一份 Apple SDK 基准");
            }
            appleList = archive.appleLists().getFirst();
        }
        Map<String, SdkCatalogModel> sdkByCode = indexSdksByCode(sdks);
        List<RuleCategoryModel> categories = loadCategories(archive.categories());
        List<RuleDefinitionModel> rules = loadRules(archive.rules());
        Map<Long, Map<String, RuleI18nModel>> i18nMap = loadI18nMap(archive.texts());
        List<TrademarkCatalogModel> trademarks = loadTrademarks(archive.trademarks());
        PolicyLibrary policies = PolicyLibraryLoader.loadLibrary(archive);
        Instant now = Instant.now();
        return new RuleEngineSnapshot(version, hash, archive.executorVersion(), now, sdks, sdkByCode,
                categories, rules, i18nMap, trademarks, policies, appleList);
    }

    private List<TrademarkCatalogModel> loadTrademarks(List<ComplianceTrademarkCatalogEntity> entities) {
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
        model.setAliases(readOptionalList(entity.getAliasesJson(), entity.getBrandCode(), "aliases"));
        model.setOwnerEntity(entity.getOwnerEntity());
        model.setRiskLevel(entity.getRiskLevel());
        model.setMatchScope(entity.getMatchScope());
        model.setSourceCode(entity.getSourceCode());
        model.setSourceUrl(entity.getSourceUrl());
        model.setVerifiedAt(entity.getVerifiedAt());
        model.setSort(entity.getSort());
        return model;
    }

    private List<RuleCategoryModel> loadCategories(List<ComplianceRuleCategoryEntity> entities) {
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

    private List<SdkCatalogModel> loadSdks(List<JsonNode> rows) {
        List<SdkCatalogModel> modules = new ArrayList<>();
        for (JsonNode row : rows) {
            try {
                SdkCatalogModel module = objectMapper.treeToValue(row, SdkCatalogModel.class);
                if (module == null || incomplete(module)) {
                    throw new RuleLoadException("sdks", "module", "模块档案为空");
                }
                modules.add(module);
            } catch (JsonProcessingException ex) {
                throw new RuleLoadException("sdks", "module", "模块档案结构错误");
            }
        }
        return modules;
    }

    private boolean incomplete(SdkCatalogModel module) {
        return missing(module.getFingerprints()) || missing(module.getVersionRules()) || missing(module.getSources())
                || missing(module.getDependencies()) || missing(module.getPolicies()) || missing(module.getPractices());
    }

    private boolean missing(List<?> rows) {
        return rows == null || rows.stream().anyMatch(item -> item == null);
    }

    private Map<String, SdkCatalogModel> indexSdksByCode(List<SdkCatalogModel> sdks) {
        Map<String, SdkCatalogModel> map = new LinkedHashMap<String, SdkCatalogModel>(sdks.size());
        for (SdkCatalogModel sdk : sdks) {
            map.put(sdk.getSdkCode(), sdk);
        }
        return map;
    }

    private List<RuleDefinitionModel> loadRules(List<ComplianceRuleDefinitionEntity> entities) {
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
        model.setCondition(readTree(entity.getConditionJson(), entity.getRuleCode(), "condition"));
        JsonNode markets = readTree(entity.getTargetMarketsJson(), entity.getRuleCode(), "targetMarkets");
        List<String> values = readStrings(markets, entity.getRuleCode(), "targetMarkets");
        model.setTargetMarkets(values);
        model.setFreePreview(Boolean.TRUE.equals(entity.getIsFreePreview()));
        model.setSort(entity.getSort());
        return model;
    }

    private Map<Long, Map<String, RuleI18nModel>> loadI18nMap(List<ComplianceRuleI18nEntity> entities) {
        Map<Long, Map<String, RuleI18nModel>> grouped = new HashMap<Long, Map<String, RuleI18nModel>>();
        for (ComplianceRuleI18nEntity entity : entities) {
            RuleI18nModel model = toI18nModel(entity);
            Map<String, RuleI18nModel> localeMap = grouped.get(entity.getRuleId());
            if (localeMap == null) {
                localeMap = new HashMap<String, RuleI18nModel>();
                grouped.put(entity.getRuleId(), localeMap);
            }
            if (localeMap.putIfAbsent(entity.getLocale(), model) != null) {
                throw new RuleLoadException(String.valueOf(entity.getRuleId()), "locale", "同语言规则文案重复");
            }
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

    /** 必填 JSON 不能在解析失败后变成空条件或全球适用。 */
    private JsonNode readTree(String raw, String code, String field) {
        if (raw == null || raw.isBlank()) {
            throw new RuleLoadException(code, field, "缺少必填 JSON");
        }
        try {
            return objectMapper.readerFor(JsonNode.class)
                    .with(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
                    .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                    .readValue(raw);
        } catch (JsonProcessingException ex) {
            throw new RuleLoadException(code, field, "JSON 解析失败，请检查格式和重复字段");
        }
    }

    private List<String> readOptionalList(String raw, String code, String field) {
        if (raw == null) {
            return List.of();
        }
        JsonNode array = readTree(raw, code, field);
        return readStrings(array, code, field);
    }

    private List<String> readStrings(JsonNode array, String code, String field) {
        if (!array.isArray()) {
            throw new RuleLoadException(code, field, "需要字符串列表");
        }
        List<String> values = new ArrayList<>();
        for (JsonNode item : array) {
            if (!item.isTextual() || item.textValue().isBlank()) {
                throw new RuleLoadException(code, field, "列表元素必须为非空字符串");
            }
            values.add(item.textValue());
        }
        return values;
    }
}
