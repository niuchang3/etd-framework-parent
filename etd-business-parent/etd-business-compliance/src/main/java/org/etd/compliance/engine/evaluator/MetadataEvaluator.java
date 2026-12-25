package org.etd.compliance.engine.evaluator;

import static org.etd.compliance.engine.evaluator.RuleConditions.isBlank;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.core.CheckReason;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.model.ScanFacts;
import org.etd.compliance.engine.model.TrademarkCatalogModel;

/** 商店文案、广告素材和商标。每个枚举项绑定一个目录类型，独立给出判断和证据引用。 */
@RequiredArgsConstructor
public enum MetadataEvaluator implements RuleEvaluator {

    METADATA_TERMS_CHECK(ComplianceEngineConstant.EVAL_METADATA_TERMS_CHECK) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            JsonNode cond = context.rule().getCondition();
            ScanFacts request = context.facts();
            JsonNode customTerms = cond.path("forbiddenTerms");
            if (customTerms.isArray() && !customTerms.isEmpty()) {
                return evalCustomForbiddenTerms(context, customTerms, request);
            }
            String text = buildCombinedMetadataText(request);
            if (text == null || text.isBlank()) {
                return context.verifyCompleteness(hasCompleteMetadata(request));
            }
            String lower = text.toLowerCase(Locale.ROOT);
            List<String> matched = new ArrayList<>();
            if (ComplianceEngineConstant.PLATFORM_IOS.equalsIgnoreCase(request.getPlatform())) {
                collectMatchedWords(lower, ANDROID_TERMS, matched);
            } else if (ComplianceEngineConstant.PLATFORM_ANDROID.equalsIgnoreCase(request.getPlatform())) {
                collectMatchedWords(lower, IOS_TERMS, matched);
            }
            if (matched.isEmpty()) {
                return context.verifyCompleteness(hasCompleteMetadata(request));
            }
            Map<String, String> params = new HashMap<>();
            params.put("matchedTerms", String.join(", ", matched));
            return context.violation(params);
        }
    },

    METADATA_PROMOTIONAL_CHECK(ComplianceEngineConstant.EVAL_METADATA_PROMOTIONAL_CHECK) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            JsonNode cond = context.rule().getCondition();
            ScanFacts request = context.facts();
            String title = !isBlank(request.getStoreTitle()) ? request.getStoreTitle() : request.getAppDisplayName();
            if (isBlank(title)) {
                return context.decide(CheckReason.VERIFIED);
            }
            JsonNode forbidden = cond.path("forbiddenTitleTerms");
            if (!forbidden.isArray() || forbidden.isEmpty()) {
                return context.decide(CheckReason.VERIFIED);
            }
            List<String> matched = new ArrayList<>();
            for (JsonNode item : forbidden) {
                String term = item.asText("").trim();
                if (!term.isEmpty() && containsBoundaryTerm(title, term)) {
                    matched.add(term);
                }
            }
            if (matched.isEmpty()) {
                return context.decide(CheckReason.VERIFIED);
            }
            Map<String, String> params = new HashMap<>();
            params.put("matchedPromoTerms", String.join(", ", matched));
            return context.violation(params);
        }
    },

    TRADEMARK_IMPERSONATION_CHECK(ComplianceEngineConstant.EVAL_TRADEMARK_IMPERSONATION_CHECK) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            JsonNode cond = context.rule().getCondition();
            ScanFacts request = context.facts();
            RuleEngineSnapshot snapshot = context.snapshot();
            List<TrademarkCatalogModel> trademarks = snapshot.getTrademarks();
            if (trademarks == null || trademarks.isEmpty()) {
                return context.verifyCompleteness(hasCompleteMetadata(request));
            }
            boolean checkTitle = cond.path("checkTitle").asBoolean(true);
            boolean checkPackage = cond.path("checkPackageName").asBoolean(true);
            boolean checkDesc = cond.path("checkDescription").asBoolean(true);
            boolean allowSafePhrase = cond.path("allowSafeCompatibilityPhrase").asBoolean(true);
            Set<String> matched = new LinkedHashSet<>();
            for (TrademarkCatalogModel brand : trademarks) {
                evaluateSingleBrand(brand, request, checkTitle, checkPackage, checkDesc, allowSafePhrase, matched);
            }
            if (matched.isEmpty()) {
                return context.verifyCompleteness(hasCompleteMetadata(request));
            }
            Map<String, String> params = new HashMap<>();
            params.put("matchedBrands", String.join(", ", matched));
            return context.violation(params);
        }
    },

    AD_COPY_POLICY_CHECK(ComplianceEngineConstant.EVAL_AD_COPY_POLICY_CHECK) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            JsonNode cond = context.rule().getCondition();
            ScanFacts request = context.facts();
            String adCopy = request.getAdCopyText();
            if (isBlank(adCopy)) {
                return context.decide(CheckReason.VERIFIED);
            }
            JsonNode forbidden = cond.path("forbiddenAdCopyTerms");
            if (!forbidden.isArray() || forbidden.isEmpty()) {
                return context.decide(CheckReason.VERIFIED);
            }
            List<String> matched = new ArrayList<>();
            for (JsonNode item : forbidden) {
                String term = item.asText("").trim();
                if (!term.isEmpty() && containsBoundaryTerm(adCopy, term)) {
                    matched.add(term);
                }
            }
            if (matched.isEmpty()) {
                return context.decide(CheckReason.VERIFIED);
            }
            Map<String, String> params = new HashMap<>();
            params.put("matchedAdCopyTerms", String.join(", ", matched));
            return context.violation(params);
        }
    };

    /** 规则目录使用的显式类型编码。 */
    @Getter
    private final String type;

    /** 缺少自定义词表时使用平台对应的跨平台描述词。 */
    private static final List<String> ANDROID_TERMS = List.of("android", "google play", "apk", "play store");
    private static final List<String> IOS_TERMS = List.of("app store", "iphone", "ipad", "testflight");
    /** 商标上下文中允许的兼容性描述前缀。 */
    private static final List<String> SAFE_COMPATIBILITY_PREFIXES = List.of(
            "compatible with ", "works on ", "works with ", "designed for ",
            "supports ", "not affiliated with ", "independent of ", "trademark of ", "trademarks of ");

    private static final Set<String> PLATFORM_PACKAGE_TOKENS = Set.of("ios", "android");

    private static void evaluateSingleBrand(
            TrademarkCatalogModel brand,
            ScanFacts request,
            boolean checkTitle,
            boolean checkPackage,
            boolean checkDesc,
            boolean allowSafePhrase,
            Set<String> matched) {
        List<String> terms = collectBrandTerms(brand);
        if (checkTitle && matchesTitleFields(request, terms)) {
            matched.add(brand.getBrandName() + " (title)");
            return;
        }
        if (checkPackage && matchesPackageIdentifier(request.getAppIdentifier(), terms)) {
            matched.add(brand.getBrandName() + " (package)");
            return;
        }
        boolean isTitleOnly = ComplianceEngineConstant.TRADEMARK_SCOPE_TITLE_ONLY
                .equalsIgnoreCase(brand.getMatchScope());
        if (checkDesc && !isTitleOnly
                && matchesDescriptionRisk(request.getStoreDescriptionText(), terms, allowSafePhrase)) {
            matched.add(brand.getBrandName() + " (description)");
        }
    }

    private static List<String> collectBrandTerms(TrademarkCatalogModel brand) {
        List<String> terms = new ArrayList<>();
        if (!isBlank(brand.getBrandName())) {
            terms.add(brand.getBrandName().trim());
        }
        if (brand.getAliases() != null) {
            for (String alias : brand.getAliases()) {
                if (!isBlank(alias)) {
                    terms.add(alias.trim());
                }
            }
        }
        return terms;
    }

    private static boolean matchesTitleFields(ScanFacts request, List<String> terms) {
        for (String term : terms) {
            if (containsBoundaryTerm(request.getStoreTitle(), term)
                    || containsBoundaryTerm(request.getAppDisplayName(), term)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesPackageIdentifier(String appIdentifier, List<String> terms) {
        if (isBlank(appIdentifier)) {
            return false;
        }
        String[] segments = appIdentifier.toLowerCase(Locale.ROOT).split("[._-]+");
        for (String term : terms) {
            String compact = term.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
            if (compact.length() < 4 || PLATFORM_PACKAGE_TOKENS.contains(compact)) {
                continue;
            }
            for (String segment : segments) {
                if (compact.equals(segment)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean matchesDescriptionRisk(String description, List<String> terms, boolean allowSafePhrase) {
        if (isBlank(description)) {
            return false;
        }
        String lowerDesc = description.toLowerCase(Locale.ROOT);
        for (String term : terms) {
            Pattern pattern = buildBoundaryPattern(term);
            Matcher matcher = pattern.matcher(lowerDesc);
            boolean hasRiskyOccurrence = false;
            while (matcher.find()) {
                if (!allowSafePhrase || !isProtectedCompatibilityContext(lowerDesc, matcher.start(), matcher.end())) {
                    hasRiskyOccurrence = true;
                    break;
                }
            }
            if (hasRiskyOccurrence) {
                return true;
            }
        }
        return false;
    }

    private static boolean isProtectedCompatibilityContext(String lowerDesc, int matchStart, int matchEnd) {
        String after = lowerDesc.substring(matchEnd, Math.min(lowerDesc.length(), matchEnd + 24));
        if (after.startsWith(" icon") || after.startsWith(" theme") || after.startsWith(" launcher")) {
            return false;
        }
        int prefixStart = Math.max(0, matchStart - 32);
        String before = lowerDesc.substring(prefixStart, matchStart);
        if (before.endsWith("official ") || before.endsWith("by ")) {
            return false;
        }
        for (String safePrefix : SAFE_COMPATIBILITY_PREFIXES) {
            if (before.endsWith(safePrefix)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsBoundaryTerm(String text, String term) {
        if (isBlank(text) || isBlank(term)) {
            return false;
        }
        Pattern pattern = buildBoundaryPattern(term);
        return pattern.matcher(text.toLowerCase(Locale.ROOT)).find();
    }

    private static Pattern buildBoundaryPattern(String term) {
        String quoted = Pattern.quote(term.toLowerCase(Locale.ROOT));
        return Pattern.compile("(?<![a-z0-9])" + quoted + "(?![a-z0-9])");
    }

    private static RuleDecision evalCustomForbiddenTerms(RuleContext context,
            JsonNode customTerms, ScanFacts request) {
        String combined = buildCombinedMetadataText(request);
        if (combined.isEmpty()) {
            return context.verifyCompleteness(hasCompleteMetadata(request));
        }
        List<String> matched = new ArrayList<>();
        for (JsonNode item : customTerms) {
            String term = item.asText("").trim();
            if (!term.isEmpty() && containsBoundaryTerm(combined, term)) {
                matched.add(term);
            }
        }
        if (matched.isEmpty()) {
            return context.verifyCompleteness(hasCompleteMetadata(request));
        }
        Map<String, String> params = new HashMap<>();
        params.put("matchedTerms", String.join(", ", matched));
        return context.violation(params);
    }

    /** 未匹配到风险词时，标题与描述都已取得才能确认通过。 */
    private static boolean hasCompleteMetadata(ScanFacts request) {
        boolean hasTitle = !isBlank(request.getStoreTitle()) || !isBlank(request.getAppDisplayName());
        return hasTitle && !isBlank(request.getStoreDescriptionText());
    }

    private static String buildCombinedMetadataText(ScanFacts request) {
        StringBuilder sb = new StringBuilder();
        if (!isBlank(request.getStoreTitle())) {
            sb.append(request.getStoreTitle()).append(' ');
        }
        if (!isBlank(request.getAppDisplayName())) {
            sb.append(request.getAppDisplayName()).append(' ');
        }
        if (!isBlank(request.getStoreDescriptionText())) {
            sb.append(request.getStoreDescriptionText());
        }
        return sb.toString().trim();
    }

    private static void collectMatchedWords(String lowerText, List<String> forbiddenWords, List<String> matched) {
        for (String word : forbiddenWords) {
            if (lowerText.contains(word)) {
                matched.add(word);
            }
        }
    }
}
