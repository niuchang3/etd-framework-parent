package org.etd.compliance.engine.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.Getter;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;

/** 不可变规则引擎内存快照，供高并发毫秒级无锁扫描使用。 */
@Getter
public class RuleEngineSnapshot {

    private final String releaseVersion;
    /** 绑定所有执行目录和政策内容。 */
    private final String snapshotHash;
    /** 历史查询返回当时的执行器版本。 */
    private final String executorVersion;
    private final Instant loadedAt;
    /** 当前执行器采用的官方 SDK 名单，历史只读投影不执行识别。 */
    private final AppleSdkList appleList;
    private final List<SdkCatalogModel> sdks;
    private final Map<String, SdkCatalogModel> sdkByCode;
    private final List<RuleCategoryModel> categories;
    private final List<RuleDefinitionModel> rules;
    private final Map<Long, Map<String, RuleI18nModel>> i18nByRuleId;
    private final List<TrademarkCatalogModel> trademarks;
    /** 本次判断与目录查询共同使用的政策依据。 */
    private final PolicyLibrary policies;
    /** 同一份关联表按规则建立反向索引，避免逐条扫描重复遍历。 */
    private final Map<String, List<String>> checkpointCodesByRule;

    public RuleEngineSnapshot(
            String releaseVersion, String snapshotHash, String executorVersion,
            Instant loadedAt,
            List<SdkCatalogModel> sdks,
            Map<String, SdkCatalogModel> sdkByCode,
            List<RuleCategoryModel> categories,
            List<RuleDefinitionModel> rules,
            Map<Long, Map<String, RuleI18nModel>> i18nByRuleId,
            List<TrademarkCatalogModel> trademarks,
            PolicyLibrary policies, AppleSdkList appleList) {
        this.appleList = appleList;
        this.policies = policies;
        this.checkpointCodesByRule = indexCheckpointCodes(policies);
        this.releaseVersion = releaseVersion;
        this.snapshotHash = snapshotHash;
        this.executorVersion = executorVersion;
        this.loadedAt = loadedAt;
        this.sdks = Collections.unmodifiableList(sdks);
        this.sdkByCode = Collections.unmodifiableMap(sdkByCode);
        this.categories = Collections.unmodifiableList(categories);
        this.rules = Collections.unmodifiableList(rules);
        this.i18nByRuleId = Collections.unmodifiableMap(i18nByRuleId);
        this.trademarks = Collections.unmodifiableList(trademarks);
    }

    private static Map<String, List<String>> indexCheckpointCodes(PolicyLibrary policies) {
        Map<String, List<String>> index = new HashMap<>();
        for (PolicyLibrary.CheckpointRule link : policies.checkpointRuleList()) {
            index.computeIfAbsent(link.ruleCode(), key -> new ArrayList<>()).add(link.checkpointCode());
        }
        index.replaceAll((code, points) -> List.copyOf(points));
        return Map.copyOf(index);
    }

    /**
     * 从本次快照的正式关联表读取检查点，不按规则文案或链接推断。
     * @param ruleCode 规则编码
     * @return 不可修改的检查点编码列表，未建立关联时为空
     */
    public List<String> getCheckpointCodeListByRule(String ruleCode) {
        List<String> codes = checkpointCodesByRule.get(ruleCode);
        return codes == null ? List.of() : codes;
    }

    /** 按请求语言解析规则文案，缺失时自动回退至英文默认文案。 */
    public RuleI18nModel resolveI18n(Long ruleId, String locale) {
        Map<String, RuleI18nModel> localeMap = this.i18nByRuleId.get(ruleId);
        if (localeMap == null || localeMap.isEmpty()) {
            return null;
        }
        String normalized = normalizeLocale(locale);
        RuleI18nModel exact = localeMap.get(normalized);
        if (exact != null) {
            return exact;
        }
        RuleI18nModel fallback = localeMap.get(ComplianceEngineConstant.LOCALE_DEFAULT);
        if (fallback != null) {
            return fallback;
        }
        return localeMap.values().iterator().next();
    }

    private String normalizeLocale(String locale) {
        if (locale == null || locale.isBlank()) {
            return ComplianceEngineConstant.LOCALE_DEFAULT;
        }
        String lower = locale.trim().toLowerCase();
        if (lower.startsWith(ComplianceEngineConstant.LOCALE_ZH)) {
            return ComplianceEngineConstant.LOCALE_ZH;
        }
        int dashIndex = lower.indexOf('-');
        if (dashIndex > 0) {
            return lower.substring(0, dashIndex);
        }
        return lower;
    }
}
