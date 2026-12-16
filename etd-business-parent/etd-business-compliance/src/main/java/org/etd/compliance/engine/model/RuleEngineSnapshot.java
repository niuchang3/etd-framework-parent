package org.etd.compliance.engine.model;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import lombok.Getter;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;

/** 不可变规则引擎内存快照，供高并发毫秒级无锁扫描使用。 */
@Getter
public class RuleEngineSnapshot {

    private final String releaseVersion;
    private final Instant loadedAt;
    private final List<SdkCatalogModel> sdks;
    private final Map<String, SdkCatalogModel> sdkByCode;
    private final List<RuleCategoryModel> categories;
    private final List<RuleDefinitionModel> rules;
    private final Map<Long, Map<String, RuleI18nModel>> i18nByRuleId;
    private final List<TrademarkCatalogModel> trademarks;

    public RuleEngineSnapshot(
            String releaseVersion,
            Instant loadedAt,
            List<SdkCatalogModel> sdks,
            Map<String, SdkCatalogModel> sdkByCode,
            List<RuleDefinitionModel> rules,
            Map<Long, Map<String, RuleI18nModel>> i18nByRuleId) {
        this(releaseVersion, loadedAt, sdks, sdkByCode, Collections.emptyList(), rules, i18nByRuleId,
                Collections.emptyList());
    }

    public RuleEngineSnapshot(
            String releaseVersion,
            Instant loadedAt,
            List<SdkCatalogModel> sdks,
            Map<String, SdkCatalogModel> sdkByCode,
            List<RuleCategoryModel> categories,
            List<RuleDefinitionModel> rules,
            Map<Long, Map<String, RuleI18nModel>> i18nByRuleId) {
        this(releaseVersion, loadedAt, sdks, sdkByCode, categories, rules, i18nByRuleId, Collections.emptyList());
    }

    public RuleEngineSnapshot(
            String releaseVersion,
            Instant loadedAt,
            List<SdkCatalogModel> sdks,
            Map<String, SdkCatalogModel> sdkByCode,
            List<RuleCategoryModel> categories,
            List<RuleDefinitionModel> rules,
            Map<Long, Map<String, RuleI18nModel>> i18nByRuleId,
            List<TrademarkCatalogModel> trademarks) {
        this.releaseVersion = releaseVersion;
        this.loadedAt = loadedAt;
        this.sdks = Collections.unmodifiableList(sdks);
        this.sdkByCode = Collections.unmodifiableMap(sdkByCode);
        this.categories = Collections.unmodifiableList(categories);
        this.rules = Collections.unmodifiableList(rules);
        this.i18nByRuleId = Collections.unmodifiableMap(i18nByRuleId);
        this.trademarks = Collections.unmodifiableList(trademarks);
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
