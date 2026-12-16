package org.etd.compliance.engine.core;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.Getter;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.controller.dto.ScanRequestDTO;
import org.etd.compliance.engine.controller.vo.AppAdsTxtProbeVO;
import org.etd.compliance.engine.controller.vo.ComplianceFindingVO;
import org.etd.compliance.engine.controller.vo.DetectedSdkVO;
import org.etd.compliance.engine.model.RuleDefinitionModel;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.model.RuleI18nModel;
import org.etd.compliance.engine.model.SdkCatalogModel;
import org.etd.compliance.engine.model.TrademarkCatalogModel;
import org.springframework.stereotype.Component;

/** 4 大支柱确定性合规规则评估引擎：逐条输出失败项与通过项，均附带官方条款原文出处。 */
@Component
public class ComplianceRuleEngine {

    /** 执行全部适用规则，返回命中风险列表与已通过检查项明细列表。 */
    public EvaluationResult evaluate(
            ScanRequestDTO request,
            List<DetectedSdkVO> detectedSdks,
            AppAdsTxtProbeVO probeResult,
            RuleEngineSnapshot snapshot,
            String locale) {
        List<ComplianceFindingVO> findings = new ArrayList<ComplianceFindingVO>();
        List<ComplianceFindingVO> passedChecks = new ArrayList<ComplianceFindingVO>();
        List<ComplianceFindingVO> skippedChecks = new ArrayList<ComplianceFindingVO>();

        for (RuleDefinitionModel rule : snapshot.getRules()) {
            if (!isApplicable(rule, request)) {
                continue;
            }
            if (shouldSkipRule(rule, request, probeResult)) {
                skippedChecks.add(renderItem(rule, Collections.emptyMap(),
                        ComplianceEngineConstant.CHECK_STATUS_SKIPPED, snapshot, locale));
                continue;
            }
            Map<String, String> params = evaluateRule(rule, request, detectedSdks, probeResult, snapshot);
            if (params == null) {
                passedChecks.add(renderItem(rule, Collections.emptyMap(),
                        ComplianceEngineConstant.CHECK_STATUS_PASSED, snapshot, locale));
                continue;
            }
            findings.add(renderItem(rule, params,
                    ComplianceEngineConstant.CHECK_STATUS_FAILED, snapshot, locale));
        }
        return new EvaluationResult(findings, passedChecks, skippedChecks);
    }

    /** 区分“真正通过(PASSED)”与“缺少输入或跳过探测(SKIPPED)”，避免虚假高分。 */
    private boolean shouldSkipRule(
            RuleDefinitionModel rule, ScanRequestDTO request, AppAdsTxtProbeVO probeResult) {
        String type = rule.getEvaluatorType();
        if (ComplianceEngineConstant.EVAL_PRIVACY_POLICY_PROBE.equals(type)) {
            return request.getPrivacyPolicyUrl() == null || request.getPrivacyPolicyUrl().isBlank()
                    || Boolean.TRUE.equals(request.getSkipDomainProbe());
        }
        if (ComplianceEngineConstant.EVAL_DEEP_LINK_PROBE.equals(type)) {
            return !Boolean.TRUE.equals(request.getCheckDeepLinks())
                    || request.getDeveloperDomain() == null || request.getDeveloperDomain().isBlank()
                    || Boolean.TRUE.equals(request.getSkipDomainProbe());
        }
        if (ComplianceEngineConstant.EVAL_METADATA_TERMS_CHECK.equals(type)) {
            return isBlank(request.getStoreDescriptionText())
                    && isBlank(request.getStoreTitle())
                    && isBlank(request.getAppDisplayName());
        }
        if (ComplianceEngineConstant.EVAL_MIN_IOS_SDK.equals(type)) {
            return request.getIosBuildSdkVersion() == null || request.getIosBuildSdkVersion().isBlank();
        }
        if (ComplianceEngineConstant.EVAL_MIN_IOS_OS_VERSION.equals(type)) {
            return request.getIosMinimumOsVersion() == null || request.getIosMinimumOsVersion().isBlank();
        }
        if (ComplianceEngineConstant.EVAL_MIN_TARGET_SDK.equals(type)) {
            return request.getTargetSdkVersion() == null;
        }
        if (ComplianceEngineConstant.EVAL_APP_ADS_TXT_CROSS_CHECK.equals(type)) {
            return Boolean.TRUE.equals(request.getSkipDomainProbe()) && probeResult == null;
        }
        if (ComplianceEngineConstant.EVAL_PRIVACY_POLICY_SDK_CONSISTENCY.equals(type)) {
            return probeResult == null || !probeResult.isPrivacyPolicyReachable();
        }
        if (ComplianceEngineConstant.EVAL_AAB_BASE_SIZE_LIMIT.equals(type)) {
            return request.getPackageSizeBytes() == null || request.getPackageSizeBytes() <= 0L;
        }
        if (ComplianceEngineConstant.EVAL_METADATA_PROMOTIONAL_CHECK.equals(type)) {
            return isBlank(request.getStoreTitle()) && isBlank(request.getAppDisplayName());
        }
        if (ComplianceEngineConstant.EVAL_PRIVACY_ENTITY_CONSISTENCY.equals(type)) {
            boolean noEntityInput = isBlank(request.getDeveloperEntityName())
                    && isBlank(request.getDeveloperContactEmail());
            return noEntityInput || probeResult == null || !probeResult.isPrivacyPolicyReachable();
        }
        if (ComplianceEngineConstant.EVAL_AD_LANDING_PAGE_PROBE.equals(type)) {
            return isBlank(request.getAdLandingPageUrl())
                    || Boolean.TRUE.equals(request.getSkipDomainProbe())
                    || probeResult == null;
        }
        if (ComplianceEngineConstant.EVAL_AD_COPY_POLICY_CHECK.equals(type)) {
            return isBlank(request.getAdCopyText());
        }
        if (ComplianceEngineConstant.EVAL_SUPPORT_URL_PROBE.equals(type)) {
            return isBlank(request.getSupportUrl())
                    || Boolean.TRUE.equals(request.getSkipDomainProbe())
                    || probeResult == null;
        }
        return false;
    }

    private boolean isApplicable(RuleDefinitionModel rule, ScanRequestDTO request) {
        String reqPlatform = request.getPlatform().trim().toLowerCase(Locale.ROOT);
        String rulePlatform = rule.getPlatform().trim().toLowerCase(Locale.ROOT);
        if (!ComplianceEngineConstant.PLATFORM_BOTH.equals(rulePlatform) && !rulePlatform.equals(reqPlatform)) {
            return false;
        }
        return matchesTargetMarket(rule.getTargetMarkets(), request.getTargetMarkets());
    }

    private boolean matchesTargetMarket(List<String> ruleMarkets, List<String> userMarkets) {
        if (ruleMarkets == null || ruleMarkets.isEmpty()) {
            return true;
        }
        for (String rm : ruleMarkets) {
            if (ComplianceEngineConstant.MARKET_GLOBAL.equalsIgnoreCase(rm)) {
                return true;
            }
        }
        if (userMarkets == null || userMarkets.isEmpty()) {
            return false;
        }
        for (String um : userMarkets) {
            for (String rm : ruleMarkets) {
                if (rm.equalsIgnoreCase(um)) {
                    return true;
                }
            }
        }
        return false;
    }

    private Map<String, String> evaluateRule(
            RuleDefinitionModel rule,
            ScanRequestDTO request,
            List<DetectedSdkVO> detectedSdks,
            AppAdsTxtProbeVO probeResult,
            RuleEngineSnapshot snapshot) {
        String type = rule.getEvaluatorType();
        JsonNode cond = rule.getCondition();
        if (ComplianceEngineConstant.EVAL_MIN_TARGET_SDK.equals(type)) {
            return evalMinTargetSdk(cond, request);
        }
        if (ComplianceEngineConstant.EVAL_MIN_SDK_VERSION.equals(type)) {
            return evalMinSdkVersion(cond, detectedSdks);
        }
        if (ComplianceEngineConstant.EVAL_MISSING_MANIFEST_KEY.equals(type)) {
            return evalMissingManifestKey(cond, request, detectedSdks);
        }
        if (ComplianceEngineConstant.EVAL_MISSING_ENTITLEMENT.equals(type)) {
            return evalMissingEntitlement(cond, request, detectedSdks);
        }
        if (ComplianceEngineConstant.EVAL_SDK_CONFLICT.equals(type)) {
            return evalSdkConflict(cond, request, detectedSdks);
        }
        if (ComplianceEngineConstant.EVAL_BOOLEAN_CONFIG_CONFLICT.equals(type)) {
            return evalBooleanConfigConflict(cond, request, detectedSdks);
        }
        if (ComplianceEngineConstant.EVAL_APP_ADS_TXT_CROSS_CHECK.equals(type)) {
            return evalAppAdsTxtCrossCheck(request, detectedSdks, probeResult);
        }
        if (ComplianceEngineConstant.EVAL_MISSING_SKADNETWORK.equals(type)) {
            return evalMissingSkAdNetwork(cond, request, detectedSdks);
        }
        if (ComplianceEngineConstant.EVAL_FORBIDDEN_PERMISSION.equals(type)) {
            return evalForbiddenPermission(cond, request);
        }
        if (ComplianceEngineConstant.EVAL_NATIVE_LIB_CHECK.equals(type)) {
            return evalNativeLibCheck(cond, request);
        }
        if (ComplianceEngineConstant.EVAL_AD_ID_POLICY_CHECK.equals(type)) {
            return evalAdIdPolicyCheck(cond, request, detectedSdks);
        }
        if (ComplianceEngineConstant.EVAL_PLIST_DESCRIPTION_QUALITY.equals(type)) {
            return evalPlistDescriptionQuality(cond, request);
        }
        if (ComplianceEngineConstant.EVAL_SCHEME_CHECK.equals(type)) {
            return evalSchemeCheck(cond, request);
        }
        if (ComplianceEngineConstant.EVAL_MIN_IOS_SDK.equals(type)) {
            return evalMinIosSdk(cond, request);
        }
        if (ComplianceEngineConstant.EVAL_REQUIRED_REASON_API_CHECK.equals(type)) {
            return evalRequiredReasonApiCheck(cond, request, detectedSdks, snapshot);
        }
        if (ComplianceEngineConstant.EVAL_PRIVACY_POLICY_PROBE.equals(type)) {
            return evalPrivacyPolicyProbe(request, probeResult);
        }
        if (ComplianceEngineConstant.EVAL_SECRET_LEAK_CHECK.equals(type)) {
            return evalSecretLeakCheck(cond, request);
        }
        if (ComplianceEngineConstant.EVAL_EXPORTED_COMPONENT_CHECK.equals(type)) {
            return evalExportedComponentCheck(request);
        }
        if (ComplianceEngineConstant.EVAL_DEBUG_SIGN_DEV_ENDPOINT.equals(type)) {
            return evalDebugSignOrDevEndpoint(request);
        }
        if (ComplianceEngineConstant.EVAL_ELF_16KB_CHECK.equals(type)) {
            return evalElf16KbCheck(request);
        }
        if (ComplianceEngineConstant.EVAL_DEEP_LINK_PROBE.equals(type)) {
            return evalDeepLinkProbe(request, probeResult);
        }
        if (ComplianceEngineConstant.EVAL_METADATA_TERMS_CHECK.equals(type)) {
            return evalMetadataTermsCheck(cond, request);
        }
        if (ComplianceEngineConstant.EVAL_VERTICAL_COMPLIANCE_CHECK.equals(type)) {
            return evalVerticalComplianceCheck(request);
        }
        if (ComplianceEngineConstant.EVAL_DEEPLINK_SCHEME_AUDIT.equals(type)) {
            return evalDeepLinkSchemeAudit(request);
        }
        if (ComplianceEngineConstant.EVAL_FAMILIES_ADS_WHITELIST.equals(type)) {
            return evalFamiliesAdsWhitelist(cond, request, detectedSdks);
        }
        if (ComplianceEngineConstant.EVAL_AD_TEST_MODE_CHECK.equals(type)) {
            return evalAdTestModeCheck(request);
        }
        if (ComplianceEngineConstant.EVAL_REGIONAL_EXTERNAL_PAYMENT.equals(type)) {
            return evalRegionalExternalPayment(request, detectedSdks);
        }
        if (ComplianceEngineConstant.EVAL_PRIVACY_SANDBOX_ADATTRIBUTION.equals(type)) {
            return evalPrivacySandboxAndAdAttribution(request, detectedSdks);
        }
        if (ComplianceEngineConstant.EVAL_IOS_SDK_SIGNATURE.equals(type)) {
            return evalIosSdkSignature(request);
        }
        if (ComplianceEngineConstant.EVAL_IOS_LOCAL_NETWORK.equals(type)) {
            return evalIosLocalNetwork(request);
        }
        if (ComplianceEngineConstant.EVAL_ANDROID_FGS_MATCH.equals(type)) {
            return evalAndroidFgsMatch(request);
        }
        if (ComplianceEngineConstant.EVAL_ANDROID_SAFETYNET.equals(type)) {
            return evalAndroidSafetyNet(request);
        }
        if (ComplianceEngineConstant.EVAL_ANDROID_EDGE_LARGE_SCREEN.equals(type)) {
            return evalAndroidEdgeAndLargeScreen(request);
        }
        if (ComplianceEngineConstant.EVAL_MIN_IOS_OS_VERSION.equals(type)) {
            return evalMinIosOsVersion(cond, request);
        }
        if (ComplianceEngineConstant.EVAL_PRIVACY_POLICY_SDK_CONSISTENCY.equals(type)) {
            return evalPrivacyPolicySdkConsistency(probeResult);
        }
        if (ComplianceEngineConstant.EVAL_PROMINENT_DISCLOSURE.equals(type)) {
            return evalProminentDisclosure(request);
        }
        if (ComplianceEngineConstant.EVAL_PRIVATE_API_CHECK.equals(type)) {
            return evalPrivateApiCheck(request);
        }
        if (ComplianceEngineConstant.EVAL_TEMPLATE_SPAM_CHECK.equals(type)) {
            return evalTemplateSpamCheck(request);
        }
        if (ComplianceEngineConstant.EVAL_PUSH_NOTIFICATION_PERM.equals(type)) {
            return evalPushNotificationPerm(request, detectedSdks);
        }
        if (ComplianceEngineConstant.EVAL_GOOGLE_ASI_VULNERABILITY.equals(type)) {
            return evalGoogleAsiVulnerability(cond, request);
        }
        if (ComplianceEngineConstant.EVAL_PLAY_ORG_ACCOUNT_REQUIRED.equals(type)) {
            return evalPlayOrgAccountRequired(request);
        }
        if (ComplianceEngineConstant.EVAL_AAB_BASE_SIZE_LIMIT.equals(type)) {
            return evalAabBaseSizeLimit(cond, request);
        }
        if (ComplianceEngineConstant.EVAL_MISSING_PURPOSE_STRING.equals(type)) {
            return evalMissingPurposeString(request);
        }
        if (ComplianceEngineConstant.EVAL_PCI_DSS_TRANSPORT.equals(type)) {
            return evalPciDssTransport(request, detectedSdks);
        }
        if (ComplianceEngineConstant.EVAL_BINARY_HYGIENE_CHECK.equals(type)) {
            return evalBinaryHygieneCheck(cond, request, detectedSdks);
        }
        if (ComplianceEngineConstant.EVAL_TRADEMARK_IMPERSONATION_CHECK.equals(type)) {
            return evalTrademarkImpersonationCheck(cond, request, snapshot);
        }
        if (ComplianceEngineConstant.EVAL_METADATA_PROMOTIONAL_CHECK.equals(type)) {
            return evalMetadataPromotionalCheck(cond, request);
        }
        if (ComplianceEngineConstant.EVAL_PRIVACY_ENTITY_CONSISTENCY.equals(type)) {
            return evalPrivacyEntityConsistency(probeResult);
        }
        if (ComplianceEngineConstant.EVAL_AD_LANDING_PAGE_PROBE.equals(type)) {
            return evalAdLandingPageProbe(cond, probeResult);
        }
        if (ComplianceEngineConstant.EVAL_AD_COPY_POLICY_CHECK.equals(type)) {
            return evalAdCopyPolicyCheck(cond, request);
        }
        if (ComplianceEngineConstant.EVAL_SUPPORT_URL_PROBE.equals(type)) {
            return evalSupportUrlProbe(probeResult);
        }
        return null;
    }

    private static final List<String> SAFE_COMPATIBILITY_PREFIXES = List.of(
            "compatible with ", "works on ", "works with ", "designed for ",
            "supports ", "not affiliated with ", "independent of ", "trademark of ", "trademarks of ");

    private static final Set<String> PLATFORM_PACKAGE_TOKENS = Set.of("ios", "android");

    private Map<String, String> evalTrademarkImpersonationCheck(
            JsonNode cond, ScanRequestDTO request, RuleEngineSnapshot snapshot) {
        List<TrademarkCatalogModel> trademarks = snapshot.getTrademarks();
        if (trademarks == null || trademarks.isEmpty()) {
            return null;
        }
        boolean checkTitle = cond.path("checkTitle").asBoolean(true);
        boolean checkPackage = cond.path("checkPackageName").asBoolean(true);
        boolean checkDesc = cond.path("checkDescription").asBoolean(true);
        boolean allowSafePhrase = cond.path("allowSafeCompatibilityPhrase").asBoolean(true);
        Set<String> matched = new LinkedHashSet<String>();
        for (TrademarkCatalogModel brand : trademarks) {
            evaluateSingleBrand(brand, request, checkTitle, checkPackage, checkDesc, allowSafePhrase, matched);
        }
        if (matched.isEmpty()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("matchedBrands", String.join(", ", matched));
        return params;
    }

    private void evaluateSingleBrand(
            TrademarkCatalogModel brand,
            ScanRequestDTO request,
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

    private List<String> collectBrandTerms(TrademarkCatalogModel brand) {
        List<String> terms = new ArrayList<String>();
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

    private boolean matchesTitleFields(ScanRequestDTO request, List<String> terms) {
        for (String term : terms) {
            if (containsBoundaryTerm(request.getStoreTitle(), term)
                    || containsBoundaryTerm(request.getAppDisplayName(), term)) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesPackageIdentifier(String appIdentifier, List<String> terms) {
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

    private boolean matchesDescriptionRisk(String description, List<String> terms, boolean allowSafePhrase) {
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

    private boolean isProtectedCompatibilityContext(String lowerDesc, int matchStart, int matchEnd) {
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

    private Map<String, String> evalMetadataPromotionalCheck(JsonNode cond, ScanRequestDTO request) {
        String title = !isBlank(request.getStoreTitle()) ? request.getStoreTitle() : request.getAppDisplayName();
        if (isBlank(title)) {
            return null;
        }
        JsonNode forbidden = cond.path("forbiddenTitleTerms");
        if (!forbidden.isArray() || forbidden.isEmpty()) {
            return null;
        }
        List<String> matched = new ArrayList<String>();
        for (JsonNode item : forbidden) {
            String term = item.asText("").trim();
            if (!term.isEmpty() && containsBoundaryTerm(title, term)) {
                matched.add(term);
            }
        }
        if (matched.isEmpty()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("matchedPromoTerms", String.join(", ", matched));
        return params;
    }

    private Map<String, String> evalPrivacyEntityConsistency(AppAdsTxtProbeVO probeResult) {
        if (probeResult == null || !probeResult.isPrivacyPolicyReachable()) {
            return null;
        }
        List<String> missing = probeResult.getPrivacyPolicyMissingEntityInfo();
        if (missing == null || missing.isEmpty()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("missingEntityInfo", String.join(", ", missing));
        return params;
    }

    private Map<String, String> evalAdLandingPageProbe(JsonNode cond, AppAdsTxtProbeVO probeResult) {
        if (probeResult == null) {
            return null;
        }
        int maxRedirects = cond.path("maxRedirects").asInt(2);
        List<String> issues = new ArrayList<String>();
        if (!probeResult.isAdLandingPageHttps()) {
            issues.add("non-HTTPS landing page");
        }
        if (!probeResult.isAdLandingPageReachable()) {
            String err = !isBlank(probeResult.getAdLandingPageError())
                    ? probeResult.getAdLandingPageError()
                    : "HTTP " + probeResult.getAdLandingPageHttpStatus();
            issues.add("unreachable (" + err + ")");
        }
        if (probeResult.isAdLandingPageCrossDomainRedirect()) {
            issues.add("cross-domain redirect to " + probeResult.getAdLandingPageFinalUrl());
        }
        if (probeResult.getAdLandingPageRedirectCount() > maxRedirects) {
            issues.add("excessive redirects (" + probeResult.getAdLandingPageRedirectCount() + ")");
        }
        List<String> missingElements = probeResult.getAdLandingPageMissingElements();
        if (missingElements != null && !missingElements.isEmpty()) {
            issues.add("missing required disclosures: " + String.join(", ", missingElements));
        }
        if (issues.isEmpty()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("landingPageIssues", String.join("; ", issues));
        return params;
    }

    private Map<String, String> evalSupportUrlProbe(AppAdsTxtProbeVO probeResult) {
        if (probeResult == null) {
            return null;
        }
        if (probeResult.isSupportUrlHttps() && probeResult.isSupportUrlReachable()) {
            return null;
        }
        String reason = !isBlank(probeResult.getSupportUrlError())
                ? probeResult.getSupportUrlError()
                : "HTTP " + probeResult.getSupportUrlHttpStatus();
        Map<String, String> params = new HashMap<String, String>();
        params.put("supportUrlError", reason);
        return params;
    }

    private Map<String, String> evalAdCopyPolicyCheck(JsonNode cond, ScanRequestDTO request) {
        String adCopy = request.getAdCopyText();
        if (isBlank(adCopy)) {
            return null;
        }
        JsonNode forbidden = cond.path("forbiddenAdCopyTerms");
        if (!forbidden.isArray() || forbidden.isEmpty()) {
            return null;
        }
        List<String> matched = new ArrayList<String>();
        for (JsonNode item : forbidden) {
            String term = item.asText("").trim();
            if (!term.isEmpty() && containsBoundaryTerm(adCopy, term)) {
                matched.add(term);
            }
        }
        if (matched.isEmpty()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("matchedAdCopyTerms", String.join(", ", matched));
        return params;
    }

    private boolean containsBoundaryTerm(String text, String term) {
        if (isBlank(text) || isBlank(term)) {
            return false;
        }
        Pattern pattern = buildBoundaryPattern(term);
        return pattern.matcher(text.toLowerCase(Locale.ROOT)).find();
    }

    private Pattern buildBoundaryPattern(String term) {
        String quoted = Pattern.quote(term.toLowerCase(Locale.ROOT));
        return Pattern.compile("(?<![a-z0-9])" + quoted + "(?![a-z0-9])");
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private Map<String, String> evalBinaryHygieneCheck(
            JsonNode cond, ScanRequestDTO request, List<DetectedSdkVO> detectedSdks) {
        String flagCode = cond.path("flagCode").asText();
        if (flagCode.isEmpty()) {
            return null;
        }
        if (cond.has("whenHasSdkCategory")
                && !hasSdkCategory(detectedSdks, cond.path("whenHasSdkCategory").asText())) {
            return null;
        }
        List<String> matched = matchBinaryHygieneFlags(request.getBinaryHygieneFlags(), flagCode);
        if (matched.isEmpty()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("hygieneDetail", String.join("; ", matched));
        return params;
    }

    private List<String> matchBinaryHygieneFlags(List<String> flags, String flagCode) {
        List<String> matched = new ArrayList<String>();
        if (flags == null || flags.isEmpty()) {
            return matched;
        }
        String prefix = flagCode + ":";
        for (String item : flags) {
            if (item == null || item.isBlank()) {
                continue;
            }
            if (flagCode.equalsIgnoreCase(item.trim())) {
                matched.add(flagCode);
            } else if (item.length() > prefix.length()
                    && item.substring(0, prefix.length()).equalsIgnoreCase(prefix)) {
                matched.add(item.substring(prefix.length()).trim());
            }
        }
        return matched;
    }

    private List<String> filterByKeywords(List<String> items, JsonNode keywordArray) {
        if (items == null || items.isEmpty()) {
            return Collections.emptyList();
        }
        if (keywordArray == null || !keywordArray.isArray() || keywordArray.isEmpty()) {
            return items;
        }
        List<String> matched = new ArrayList<String>();
        for (String item : items) {
            if (item != null && containsAnyKeyword(item.toLowerCase(Locale.ROOT), keywordArray)) {
                matched.add(item);
            }
        }
        return matched;
    }

    private boolean containsAnyKeyword(String lowerItem, JsonNode keywordArray) {
        for (JsonNode kw : keywordArray) {
            String token = kw.asText().toLowerCase(Locale.ROOT);
            if (!token.isEmpty() && lowerItem.contains(token)) {
                return true;
            }
        }
        return false;
    }

    private Map<String, String> evalPciDssTransport(ScanRequestDTO request, List<DetectedSdkVO> detectedSdks) {
        if (!hasSdkCategory(detectedSdks, ComplianceEngineConstant.CATEGORY_THIRD_PARTY_PAYMENT)) {
            return null;
        }
        List<String> issues = new ArrayList<String>();
        if (Boolean.TRUE.equals(request.getUsesCleartextTraffic())) {
            issues.add("android:usesCleartextTraffic=true");
        }
        if (Boolean.TRUE.equals(request.getAtsAllowsArbitraryLoads())) {
            issues.add("NSAllowsArbitraryLoads=true");
        }
        if (Boolean.TRUE.equals(request.getDebuggable())) {
            issues.add("android:debuggable=true");
        }
        if (request.getAsiSecurityFindings() != null) {
            for (String finding : request.getAsiSecurityFindings()) {
                if (finding != null && (finding.contains("SSL") || finding.contains("HostnameVerifier"))) {
                    issues.add(finding);
                }
            }
        }
        if (issues.isEmpty()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("pciIssues", String.join("; ", issues));
        return params;
    }

    private Map<String, String> evalMissingPurposeString(ScanRequestDTO request) {
        List<String> missingKeys = request.getMissingPurposeStrings();
        if (missingKeys == null || missingKeys.isEmpty()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("missingPurposeStrings", String.join(", ", missingKeys));
        return params;
    }

    private Map<String, String> evalPrivateApiCheck(ScanRequestDTO request) {
        List<String> symbols = request.getDetectedPrivateApiSymbols();
        if (symbols == null || symbols.isEmpty()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("privateSymbols", String.join(", ", symbols));
        return params;
    }

    private Map<String, String> evalTemplateSpamCheck(ScanRequestDTO request) {
        List<String> indicators = new ArrayList<String>();
        if (request.getTemplateSpamIndicators() != null) {
            indicators.addAll(request.getTemplateSpamIndicators());
        }
        String appId = request.getAppIdentifier();
        if (appId != null) {
            String lower = appId.toLowerCase(Locale.ROOT);
            if (lower.startsWith("com.example.") || lower.startsWith("com.company.")
                    || lower.startsWith("com.mycompany.") || lower.startsWith("com.template.")) {
                indicators.add("default template package prefix: " + appId);
            }
        }
        if (indicators.isEmpty()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("spamIndicators", String.join(", ", indicators));
        return params;
    }

    private Map<String, String> evalPushNotificationPerm(
            ScanRequestDTO request, List<DetectedSdkVO> detectedSdks) {
        if (request.getTargetSdkVersion() != null && request.getTargetSdkVersion() < 33) {
            return null;
        }
        boolean hasPushSdk = hasSdkCode(detectedSdks, "firebase_messaging")
                || hasSdkCode(detectedSdks, "onesignal_sdk")
                || hasSdkCode(detectedSdks, "braze_sdk");
        if (!hasPushSdk) {
            return null;
        }
        if (hasPermission(request, "android.permission.POST_NOTIFICATIONS")) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("detail", "Push SDK detected without android.permission.POST_NOTIFICATIONS");
        return params;
    }

    private Map<String, String> evalGoogleAsiVulnerability(JsonNode cond, ScanRequestDTO request) {
        List<String> matched = filterByKeywords(request.getAsiSecurityFindings(), cond.path("includeKeywords"));
        if (matched.isEmpty()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("asiFindings", String.join(", ", matched));
        return params;
    }

    private Map<String, String> evalPlayOrgAccountRequired(ScanRequestDTO request) {
        if (!Boolean.TRUE.equals(request.getIsNewPersonalPlayAccount())) {
            return null;
        }
        List<String> sensitiveVerticals = new ArrayList<String>();
        if (request.getVerticalCategories() != null) {
            for (String v : request.getVerticalCategories()) {
                if ("FINANCE_CRYPTO".equalsIgnoreCase(v) || "HEALTH".equalsIgnoreCase(v)
                        || "GOVERNMENT".equalsIgnoreCase(v)) {
                    sensitiveVerticals.add(v.toUpperCase(Locale.ROOT));
                }
            }
        }
        if (hasPermission(request, "android.permission.BIND_VPN_SERVICE")) {
            sensitiveVerticals.add("VPN");
        }
        if (sensitiveVerticals.isEmpty()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("verticals", String.join(", ", sensitiveVerticals));
        return params;
    }

    private Map<String, String> evalAabBaseSizeLimit(JsonNode cond, ScanRequestDTO request) {
        Long bytes = request.getPackageSizeBytes();
        if (bytes == null || bytes <= 0L) {
            return null;
        }
        long maxMb = cond.path("maxBaseSizeMb").asLong(200L);
        long sizeMb = bytes / (1024L * 1024L);
        if (sizeMb <= maxMb) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("currentSizeMb", String.valueOf(sizeMb));
        params.put("maxSizeMb", String.valueOf(maxMb));
        return params;
    }

    private Map<String, String> evalPrivacyPolicySdkConsistency(AppAdsTxtProbeVO probeResult) {
        if (probeResult == null || !probeResult.isPrivacyPolicyReachable()) {
            return null;
        }
        List<String> missing = probeResult.getPrivacyPolicyMissingSdkMentions();
        if (missing == null || missing.isEmpty()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("undisclosedSdks", String.join(", ", missing));
        return params;
    }

    private Map<String, String> evalProminentDisclosure(ScanRequestDTO request) {
        if (Boolean.TRUE.equals(request.getHasProminentDisclosure())) {
            return null;
        }
        List<String> sensitive = List.of(
                "android.permission.ACCESS_FINE_LOCATION",
                "android.permission.ACCESS_COARSE_LOCATION",
                "android.permission.ACCESS_BACKGROUND_LOCATION",
                "android.permission.READ_CONTACTS",
                "android.permission.CAMERA",
                "android.permission.RECORD_AUDIO",
                "android.permission.READ_MEDIA_IMAGES",
                "android.permission.READ_MEDIA_VIDEO",
                "android.permission.QUERY_ALL_PACKAGES");
        List<String> matched = new ArrayList<String>();
        for (String perm : sensitive) {
            if (hasPermission(request, perm)) {
                matched.add(perm.replace("android.permission.", ""));
            }
        }
        if (matched.isEmpty()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("sensitivePermissions", String.join(", ", matched));
        return params;
    }

    private Map<String, String> evalMinIosOsVersion(JsonNode cond, ScanRequestDTO request) {
        String currentOs = request.getIosMinimumOsVersion();
        if (currentOs == null || currentOs.isBlank()) {
            return null;
        }
        String minOs = cond.path("minOsVersion").asText("13.0");
        if (compareMajorMinor(currentOs, minOs) >= 0) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("currentMinOs", currentOs.trim());
        params.put("requiredMinOs", minOs);
        return params;
    }

    private Map<String, String> evalIosSdkSignature(ScanRequestDTO request) {
        List<String> unsigned = request.getUnsignedSdkFrameworks();
        if (unsigned == null || unsigned.isEmpty()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("unsignedFrameworks", String.join(", ", unsigned));
        return params;
    }

    private Map<String, String> evalIosLocalNetwork(ScanRequestDTO request) {
        List<String> bonjour = request.getBonjourServices();
        if (bonjour == null || bonjour.isEmpty()) {
            return null;
        }
        Map<String, String> keys = request.getManifestKeys();
        boolean hasDesc = keys != null
                && keys.containsKey("NSLocalNetworkUsageDescription")
                && !keys.get("NSLocalNetworkUsageDescription").isBlank();
        if (hasDesc) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("bonjourServices", String.join(", ", bonjour));
        return params;
    }

    private static final Map<String, String> FGS_TYPE_TO_PERMISSION = buildFgsTypePermissionMap();

    private static Map<String, String> buildFgsTypePermissionMap() {
        Map<String, String> map = new HashMap<String, String>();
        map.put("camera", "android.permission.FOREGROUND_SERVICE_CAMERA");
        map.put("connecteddevice", "android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE");
        map.put("datasync", "android.permission.FOREGROUND_SERVICE_DATA_SYNC");
        map.put("health", "android.permission.FOREGROUND_SERVICE_HEALTH");
        map.put("location", "android.permission.FOREGROUND_SERVICE_LOCATION");
        map.put("mediaplayback", "android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK");
        map.put("mediaprojection", "android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION");
        map.put("microphone", "android.permission.FOREGROUND_SERVICE_MICROPHONE");
        map.put("phonecall", "android.permission.FOREGROUND_SERVICE_PHONE_CALL");
        map.put("remotemessaging", "android.permission.FOREGROUND_SERVICE_REMOTE_MESSAGING");
        map.put("specialuse", "android.permission.FOREGROUND_SERVICE_SPECIAL_USE");
        map.put("systemexempted", "android.permission.FOREGROUND_SERVICE_SYSTEM_EXEMPTED");
        return Collections.unmodifiableMap(map);
    }

    private Map<String, String> evalAndroidFgsMatch(ScanRequestDTO request) {
        if (!hasPermission(request, "android.permission.FOREGROUND_SERVICE")) {
            return null;
        }
        List<String> declaredTypes = request.getForegroundServiceTypes();
        boolean hasFgsType = declaredTypes != null && !declaredTypes.isEmpty();
        boolean missingFgsType = !hasFgsType || Boolean.TRUE.equals(request.getHasServiceMissingFgsType());
        List<String> missingPerms = findMissingGranularFgsPermissions(request, declaredTypes);
        boolean hasAnyGranularPerm = hasAnyGranularFgsPermission(request);

        if (!missingFgsType && hasAnyGranularPerm && missingPerms.isEmpty()) {
            return null;
        }
        List<String> reasons = new ArrayList<String>();
        if (missingFgsType) {
            reasons.add("missing android:foregroundServiceType on <service>");
        }
        if (!missingPerms.isEmpty()) {
            reasons.add("missing matching granular permissions: " + String.join(", ", missingPerms));
        } else if (!hasAnyGranularPerm) {
            reasons.add("missing granular android.permission.FOREGROUND_SERVICE_*");
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("fgsIssues", String.join("; ", reasons));
        return params;
    }

    private boolean hasAnyGranularFgsPermission(ScanRequestDTO request) {
        if (request.getPermissions() == null) {
            return false;
        }
        for (String perm : request.getPermissions()) {
            if (perm != null && perm.startsWith("android.permission.FOREGROUND_SERVICE_")) {
                return true;
            }
        }
        return false;
    }

    private List<String> findMissingGranularFgsPermissions(ScanRequestDTO request, List<String> declaredTypes) {
        List<String> missing = new ArrayList<String>();
        if (declaredTypes == null) {
            return missing;
        }
        for (String rawType : declaredTypes) {
            if (rawType == null || rawType.isBlank()) {
                continue;
            }
            for (String token : rawType.split("\\|")) {
                String normalized = token.trim().toLowerCase(Locale.ROOT);
                String requiredPerm = FGS_TYPE_TO_PERMISSION.get(normalized);
                if (requiredPerm != null && !hasPermission(request, requiredPerm) && !missing.contains(requiredPerm)) {
                    missing.add(requiredPerm);
                }
            }
        }
        return missing;
    }

    private Map<String, String> evalAndroidSafetyNet(ScanRequestDTO request) {
        if (!Boolean.TRUE.equals(request.getUsesDeprecatedSafetyNet())) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("detail", "SafetyNet Attestation API detected");
        return params;
    }

    private Map<String, String> evalAndroidEdgeAndLargeScreen(ScanRequestDTO request) {
        if (!Boolean.TRUE.equals(request.getLocksOrientationOrNonResizable())) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("detail", "resizeableActivity=false or locked screenOrientation");
        return params;
    }

    private Map<String, String> evalFamiliesAdsWhitelist(
            JsonNode cond, ScanRequestDTO request, List<DetectedSdkVO> detectedSdks) {
        if (!Boolean.TRUE.equals(request.getTargetsChildrenUnder13())) {
            return null;
        }
        Set<String> certified = new LinkedHashSet<String>();
        JsonNode listNode = cond.path("certifiedSdkCodes");
        if (listNode.isArray()) {
            for (JsonNode item : listNode) {
                certified.add(item.asText().toLowerCase(Locale.ROOT));
            }
        }
        List<String> nonCertified = new ArrayList<String>();
        for (DetectedSdkVO sdk : detectedSdks) {
            if (!ComplianceEngineConstant.CATEGORY_AD_NETWORK.equalsIgnoreCase(sdk.getSdkCategory())) {
                continue;
            }
            if (!certified.contains(sdk.getSdkCode().toLowerCase(Locale.ROOT))) {
                nonCertified.add(sdk.getSdkName());
            }
        }
        if (nonCertified.isEmpty()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("nonCertifiedSdks", String.join(", ", nonCertified));
        return params;
    }

    private Map<String, String> evalAdTestModeCheck(ScanRequestDTO request) {
        List<String> indicators = request.getAdTestModeIndicators();
        if (indicators == null || indicators.isEmpty()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("adTestIndicators", String.join(", ", indicators));
        return params;
    }

    private Map<String, String> evalRegionalExternalPayment(
            ScanRequestDTO request, List<DetectedSdkVO> detectedSdks) {
        if (!ComplianceEngineConstant.GOODS_DIGITAL.equalsIgnoreCase(request.getBusinessGoodsType())) {
            return null;
        }
        if (!hasSdkCategory(detectedSdks, ComplianceEngineConstant.CATEGORY_THIRD_PARTY_PAYMENT)) {
            return null;
        }
        List<String> markets = request.getTargetMarkets();
        if (markets == null || markets.isEmpty()) {
            return null;
        }
        boolean hasEea = containsMarket(markets, "EEA");
        boolean hasKr = containsMarket(markets, "KR");
        boolean hasUs = containsMarket(markets, "US");
        if (ComplianceEngineConstant.PLATFORM_IOS.equalsIgnoreCase(request.getPlatform()) && (hasEea || hasUs)) {
            List<String> ents = request.getEntitlements();
            boolean hasLinkEnt = ents != null && (ents.contains("com.apple.developer.storekit.external-purchase-link")
                    || ents.contains("com.apple.developer.storekit.external-purchase"));
            if (!hasLinkEnt) {
                Map<String, String> params = new HashMap<String, String>();
                params.put("region", hasEea ? "EEA (iOS DMA)" : "US (Apple Storefront External Link)");
                params.put("requirement", "com.apple.developer.storekit.external-purchase-link entitlement");
                return params;
            }
        }
        if (ComplianceEngineConstant.PLATFORM_ANDROID.equalsIgnoreCase(request.getPlatform())
                && (hasEea || hasKr || hasUs)
                && !Boolean.TRUE.equals(request.getHasGoogleExternalBillingDeclared())) {
            Map<String, String> params = new HashMap<String, String>();
            params.put("region", hasEea ? "EEA" : (hasKr ? "KR" : "US"));
            params.put("requirement", "Google Play User Choice Billing / External Transaction API declaration");
            return params;
        }
        return null;
    }

    private boolean containsMarket(List<String> markets, String target) {
        for (String m : markets) {
            if (target.equalsIgnoreCase(m)) {
                return true;
            }
        }
        return false;
    }

    private Map<String, String> evalPrivacySandboxAndAdAttribution(
            ScanRequestDTO request, List<DetectedSdkVO> detectedSdks) {
        if (!hasSdkCategory(detectedSdks, ComplianceEngineConstant.CATEGORY_AD_NETWORK)) {
            return null;
        }
        if (ComplianceEngineConstant.PLATFORM_IOS.equalsIgnoreCase(request.getPlatform())) {
            Map<String, String> keys = request.getManifestKeys();
            boolean hasEndpoint = keys != null && keys.containsKey("NSAdvertisingAttributionReportEndpoint")
                    && !keys.get("NSAdvertisingAttributionReportEndpoint").isBlank();
            if (!hasEndpoint) {
                Map<String, String> params = new HashMap<String, String>();
                params.put("detail", "NSAdvertisingAttributionReportEndpoint (AdAttributionKit / SKAN 4.0)");
                return params;
            }
            return null;
        }
        if (ComplianceEngineConstant.PLATFORM_ANDROID.equalsIgnoreCase(request.getPlatform())) {
            boolean hasAdServices = hasPermission(request, "android.permission.ACCESS_ADSERVICES_AD_ID")
                    || hasPermission(request, "android.permission.ACCESS_ADSERVICES_ATTRIBUTION")
                    || hasPermission(request, "android.permission.ACCESS_ADSERVICES_TOPICS");
            if (hasAdServices) {
                Map<String, String> params = new HashMap<String, String>();
                params.put("detail", "ACCESS_ADSERVICES_* permissions detected (Google Privacy Sandbox on Android)");
                return params;
            }
        }
        return null;
    }

    private Map<String, String> evalDeepLinkSchemeAudit(ScanRequestDTO request) {
        List<String> issues = new ArrayList<String>();
        List<String> riskySchemes = List.of(
                "myapp", "example", "test", "demo", "exp", "app", "open", "pay", "localhost", "your_scheme");
        if (request.getRegisteredUrlSchemes() != null) {
            for (String scheme : request.getRegisteredUrlSchemes()) {
                if (scheme == null || scheme.isBlank()) {
                    continue;
                }
                String lower = scheme.trim().toLowerCase(Locale.ROOT);
                if (riskySchemes.contains(lower) || lower.contains("your_app_id") || lower.contains("placeholder")) {
                    issues.add("risky/placeholder scheme: " + scheme + "://");
                }
            }
        }
        if (request.getUnverifiedHttpLinkHosts() != null && !request.getUnverifiedHttpLinkHosts().isEmpty()) {
            issues.add("missing android:autoVerify=true for hosts: "
                    + String.join(", ", request.getUnverifiedHttpLinkHosts()));
        }
        if (issues.isEmpty()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("deepLinkIssues", String.join("; ", issues));
        return params;
    }

    private Map<String, String> evalSecretLeakCheck(JsonNode cond, ScanRequestDTO request) {
        List<String> matched = filterByKeywords(request.getDetectedSecretTypes(), cond.path("includeKeywords"));
        if (matched.isEmpty()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("secretList", String.join(", ", matched));
        return params;
    }

    private Map<String, String> evalExportedComponentCheck(ScanRequestDTO request) {
        List<String> components = request.getUnprotectedExportedComponents();
        if (components == null || components.isEmpty()) {
            return null;
        }
        List<String> preview = components.size() > 8 ? components.subList(0, 8) : components;
        Map<String, String> params = new HashMap<String, String>();
        params.put("exportedCount", String.valueOf(components.size()));
        params.put("exportedComponents", String.join(", ", preview));
        return params;
    }

    private Map<String, String> evalDebugSignOrDevEndpoint(ScanRequestDTO request) {
        List<String> issues = new ArrayList<String>();
        if (Boolean.TRUE.equals(request.getDebugSigned())) {
            issues.add("Android Debug Certificate (CN=Android Debug)");
        }
        if (request.getDevEndpoints() != null && !request.getDevEndpoints().isEmpty()) {
            issues.addAll(request.getDevEndpoints());
        }
        if (issues.isEmpty()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("debugIssues", String.join(", ", issues));
        return params;
    }

    private Map<String, String> evalElf16KbCheck(ScanRequestDTO request) {
        List<String> unaligned = request.getUnaligned16KbSoLibs();
        if (unaligned == null || unaligned.isEmpty()) {
            return null;
        }
        List<String> preview = unaligned.size() > 8 ? unaligned.subList(0, 8) : unaligned;
        Map<String, String> params = new HashMap<String, String>();
        params.put("unalignedCount", String.valueOf(unaligned.size()));
        params.put("unalignedLibs", String.join(", ", preview));
        return params;
    }

    private Map<String, String> evalDeepLinkProbe(ScanRequestDTO request, AppAdsTxtProbeVO probeResult) {
        if (!Boolean.TRUE.equals(request.getCheckDeepLinks())) {
            return null;
        }
        if (request.getDeveloperDomain() == null || request.getDeveloperDomain().isBlank()) {
            return null;
        }
        if (probeResult == null) {
            return null;
        }
        if (probeResult.isDeepLinkReachable() && probeResult.isDeepLinkAppIdMatched()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("wellKnownUrl", probeResult.getDeepLinkWellKnownUrl() == null ? "" : probeResult.getDeepLinkWellKnownUrl());
        String err = probeResult.getDeepLinkError();
        params.put("reason", err == null || err.isBlank() ? "unreachable or app ID mismatch" : err);
        return params;
    }

    private Map<String, String> evalMetadataTermsCheck(JsonNode cond, ScanRequestDTO request) {
        JsonNode customTerms = cond.path("forbiddenTerms");
        if (customTerms.isArray() && !customTerms.isEmpty()) {
            return evalCustomForbiddenTerms(customTerms, request);
        }
        String text = request.getStoreDescriptionText();
        if (text == null || text.isBlank()) {
            return null;
        }
        String lower = text.toLowerCase(Locale.ROOT);
        List<String> matched = new ArrayList<String>();
        if (ComplianceEngineConstant.PLATFORM_IOS.equalsIgnoreCase(request.getPlatform())) {
            collectMatchedWords(lower, List.of("android", "google play", "apk", "play store"), matched);
        } else if (ComplianceEngineConstant.PLATFORM_ANDROID.equalsIgnoreCase(request.getPlatform())) {
            collectMatchedWords(lower, List.of("app store", "iphone", "ipad", "testflight"), matched);
        }
        if (matched.isEmpty()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("matchedTerms", String.join(", ", matched));
        return params;
    }

    private Map<String, String> evalCustomForbiddenTerms(JsonNode customTerms, ScanRequestDTO request) {
        String combined = buildCombinedMetadataText(request);
        if (combined.isEmpty()) {
            return null;
        }
        List<String> matched = new ArrayList<String>();
        for (JsonNode item : customTerms) {
            String term = item.asText("").trim();
            if (!term.isEmpty() && containsBoundaryTerm(combined, term)) {
                matched.add(term);
            }
        }
        if (matched.isEmpty()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("matchedTerms", String.join(", ", matched));
        return params;
    }

    private String buildCombinedMetadataText(ScanRequestDTO request) {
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

    private void collectMatchedWords(String lowerText, List<String> forbiddenWords, List<String> matched) {
        for (String word : forbiddenWords) {
            if (lowerText.contains(word)) {
                matched.add(word);
            }
        }
    }

    private Map<String, String> evalVerticalComplianceCheck(ScanRequestDTO request) {
        Set<String> verticals = new LinkedHashSet<String>();
        if (request.getVerticalCategories() != null) {
            for (String v : request.getVerticalCategories()) {
                if (v != null && !v.isBlank()) {
                    verticals.add(v.trim().toUpperCase(Locale.ROOT));
                }
            }
        }
        if (request.getPermissions() != null) {
            for (String perm : request.getPermissions()) {
                if (perm != null && perm.toLowerCase(Locale.ROOT).startsWith("android.permission.health.")) {
                    verticals.add("HEALTH");
                }
            }
        }
        if (verticals.isEmpty()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("verticals", String.join(", ", verticals));
        return params;
    }

    private Map<String, String> evalMinIosSdk(JsonNode cond, ScanRequestDTO request) {
        String currentVersion = request.getIosBuildSdkVersion();
        if (currentVersion == null || currentVersion.isBlank()) {
            return null;
        }
        String minIosSdk = cond.path("minIosSdk").asText("26.0");
        if (compareMajorMinor(currentVersion, minIosSdk) >= 0) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("currentIosSdk", currentVersion.trim());
        params.put("minIosSdk", minIosSdk);
        return params;
    }

    private int compareMajorMinor(String current, String required) {
        int[] cur = parseMajorMinor(current);
        int[] req = parseMajorMinor(required);
        if (cur[0] != req[0]) {
            return Integer.compare(cur[0], req[0]);
        }
        return Integer.compare(cur[1], req[1]);
    }

    private int[] parseMajorMinor(String version) {
        String core = version.split("[-+]")[0];
        String digits = core.replaceAll("[^0-9.]", "");
        if (digits.isEmpty()) {
            return new int[] { 0, 0 };
        }
        String[] parts = digits.split("\\.");
        int major = parts.length > 0 ? parseIntSafe(parts[0]) : 0;
        int minor = parts.length > 1 ? parseIntSafe(parts[1]) : 0;
        return new int[] { major, minor };
    }

    private int parseIntSafe(String token) {
        if (token == null || token.isEmpty()) {
            return 0;
        }
        try {
            return Integer.parseInt(token);
        } catch (NumberFormatException ex) {
            return Integer.MAX_VALUE;
        }
    }

    private Map<String, String> evalRequiredReasonApiCheck(
            JsonNode cond, ScanRequestDTO request, List<DetectedSdkVO> detectedSdks, RuleEngineSnapshot snapshot) {
        if (!Boolean.TRUE.equals(request.getHasPrivacyManifest())) {
            return null;
        }
        Set<String> required = collectRequiredReasonApiCategories(detectedSdks, snapshot);
        if (request.getDetectedRequiredReasonApis() != null) {
            for (String apiCat : request.getDetectedRequiredReasonApis()) {
                if (apiCat != null && !apiCat.isBlank()) {
                    required.add(apiCat.trim());
                }
            }
        }
        if (required.isEmpty()) {
            return null;
        }
        String targetCategory = cond.path("targetCategory").asText();
        Set<String> declared = normalizeDeclaredApis(request.getDeclaredRequiredReasonApis());
        List<String> missing = new ArrayList<String>();
        for (String category : required) {
            if (!targetCategory.isEmpty() && !targetCategory.equalsIgnoreCase(category)) {
                continue;
            }
            if (!declared.contains(category.toLowerCase(Locale.ROOT))) {
                missing.add(category);
            }
        }
        if (missing.isEmpty()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("missingCategories", String.join(", ", missing));
        return params;
    }

    private Set<String> collectRequiredReasonApiCategories(
            List<DetectedSdkVO> detectedSdks, RuleEngineSnapshot snapshot) {
        Set<String> categories = new LinkedHashSet<String>();
        for (DetectedSdkVO sdkVo : detectedSdks) {
            SdkCatalogModel model = snapshot.getSdkByCode().get(sdkVo.getSdkCode());
            if (model == null || model.getApplePrivacyManifest() == null) {
                continue;
            }
            JsonNode apis = model.getApplePrivacyManifest().path("requiredReasonApis");
            if (!apis.isArray()) {
                continue;
            }
            for (JsonNode api : apis) {
                String cat = api.path("category").asText();
                if (!cat.isBlank()) {
                    categories.add(cat);
                }
            }
        }
        return categories;
    }

    private Set<String> normalizeDeclaredApis(List<String> declaredApis) {
        Set<String> set = new LinkedHashSet<String>();
        if (declaredApis == null) {
            return set;
        }
        for (String api : declaredApis) {
            if (api != null && !api.isBlank()) {
                set.add(api.trim().toLowerCase(Locale.ROOT));
            }
        }
        return set;
    }

    private Map<String, String> evalPrivacyPolicyProbe(ScanRequestDTO request, AppAdsTxtProbeVO probeResult) {
        String url = request.getPrivacyPolicyUrl();
        if (url == null || url.isBlank()) {
            return null;
        }
        String trimmed = url.trim();
        if (!trimmed.toLowerCase(Locale.ROOT).startsWith("https://")) {
            Map<String, String> params = new HashMap<String, String>();
            params.put("privacyPolicyUrl", trimmed);
            params.put("reason", "must use HTTPS");
            return params;
        }
        if (probeResult == null || probeResult.isPrivacyPolicyReachable()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("privacyPolicyUrl", trimmed);
        String reason = probeResult.getPrivacyPolicyError();
        params.put("reason", reason == null || reason.isBlank() ? "unreachable" : reason);
        return params;
    }

    private Map<String, String> evalMinTargetSdk(JsonNode cond, ScanRequestDTO request) {
        int minSdk = cond.path("minTargetSdk").asInt(36);
        Integer currentSdk = request.getTargetSdkVersion();
        if (currentSdk == null || currentSdk >= minSdk) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("currentSdk", String.valueOf(currentSdk));
        params.put("minTargetSdk", String.valueOf(minSdk));
        return params;
    }

    private Map<String, String> evalMinSdkVersion(JsonNode cond, List<DetectedSdkVO> detectedSdks) {
        String targetSdkCode = cond.path("sdkCode").asText("");
        List<String> outdated = new ArrayList<String>();
        for (DetectedSdkVO sdk : detectedSdks) {
            if (!targetSdkCode.isEmpty() && !targetSdkCode.equalsIgnoreCase(sdk.getSdkCode())) {
                continue;
            }
            if (Boolean.FALSE.equals(sdk.getVersionCompliant())) {
                outdated.add(sdk.getSdkName() + " (" + sdk.getDetectedVersion()
                        + " < " + sdk.getMinCompliantVersion() + ")");
            }
        }
        if (outdated.isEmpty()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("outdatedSdks", String.join(", ", outdated));
        return params;
    }

    private Map<String, String> evalMissingManifestKey(
            JsonNode cond, ScanRequestDTO request, List<DetectedSdkVO> detectedSdks) {
        if (cond.has("checkField") && "hasPrivacyManifest".equals(cond.path("checkField").asText())) {
            return Boolean.TRUE.equals(request.getHasPrivacyManifest()) ? null : new HashMap<String, String>();
        }
        if (cond.has("requiredPlistKeys")) {
            Map<String, String> keys = request.getManifestKeys();
            for (JsonNode keyNode : cond.path("requiredPlistKeys")) {
                String key = keyNode.asText();
                if (keys == null || !keys.containsKey(key) || keys.get(key) == null || keys.get(key).isBlank()) {
                    Map<String, String> params = new HashMap<String, String>();
                    params.put("missingKey", key);
                    return params;
                }
            }
            return null;
        }
        if (cond.has("requireCmpForSdks")
                || cond.has("requireCmpForCategories")
                || cond.has("requireConsentModeV2ForSdks")) {
            return evalEeaConsentRequirements(cond, request, detectedSdks);
        }
        return null;
    }

    private Map<String, String> evalEeaConsentRequirements(
            JsonNode cond, ScanRequestDTO request, List<DetectedSdkVO> detectedSdks) {
        boolean needsCmp = hasAnySdkCode(detectedSdks, cond.path("requireCmpForSdks"))
                || hasAnySdkCategory(detectedSdks, cond.path("requireCmpForCategories"));
        boolean needsV2 = hasAnySdkCode(detectedSdks, cond.path("requireConsentModeV2ForSdks"));
        if (!needsCmp && !needsV2) {
            return null;
        }
        String cmpCategory = cond.path("requireAnySdkCategory").asText(ComplianceEngineConstant.CATEGORY_CMP);
        boolean missingCmp = needsCmp && !hasSdkCategory(detectedSdks, cmpCategory);
        boolean missingV2 = needsV2 && !Boolean.TRUE.equals(request.getHasConsentModeV2Keys());
        if (missingCmp || missingV2) {
            return new HashMap<String, String>();
        }
        return null;
    }

    private boolean hasAnySdkCategory(List<DetectedSdkVO> sdks, JsonNode categoryArray) {
        if (categoryArray == null || !categoryArray.isArray()) {
            return false;
        }
        for (JsonNode node : categoryArray) {
            if (hasSdkCategory(sdks, node.asText())) {
                return true;
            }
        }
        return false;
    }

    private Map<String, String> evalMissingEntitlement(
            JsonNode cond, ScanRequestDTO request, List<DetectedSdkVO> detectedSdks) {
        List<String> matchedNames = findSdkNamesByCategory(detectedSdks, cond.path("hasSdkCategory").asText());
        if (matchedNames.isEmpty() || hasEntitlement(request, cond.path("requiredEntitlement").asText())) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("detectedSdks", String.join(", ", matchedNames));
        return params;
    }

    private Map<String, String> evalSdkConflict(
            JsonNode cond, ScanRequestDTO request, List<DetectedSdkVO> detectedSdks) {
        if (cond.has("hasAnySdk") && cond.has("requireFlagFalse")) {
            if (hasAnySdkCode(detectedSdks, cond.path("hasAnySdk"))
                    && !readBooleanFlag(request, cond.path("requireFlagFalse").asText())) {
                return new HashMap<String, String>();
            }
            return null;
        }
        if (cond.has("hasSdkCode") && cond.has("whenQuestionnaireTrue")) {
            if (hasSdkCode(detectedSdks, cond.path("hasSdkCode").asText())
                    && readBooleanFlag(request, cond.path("whenQuestionnaireTrue").asText())) {
                return new HashMap<String, String>();
            }
            return null;
        }
        List<String> matchedNames = findSdkNamesByCategory(detectedSdks, cond.path("hasSdkCategory").asText());
        if (matchedNames.isEmpty()) {
            return null;
        }
        if (cond.has("requireFlagFalse") && readBooleanFlag(request, cond.path("requireFlagFalse").asText())) {
            return null;
        }
        String requiredGoods = cond.path("businessGoodsType").asText();
        if (!requiredGoods.isEmpty() && !requiredGoods.equalsIgnoreCase(request.getBusinessGoodsType())) {
            return null;
        }
        if (hasExemptEntitlement(cond, request) || isExemptByFlag(cond, request)) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("detectedSdks", String.join(", ", matchedNames));
        return params;
    }

    private boolean isExemptByFlag(JsonNode cond, ScanRequestDTO request) {
        String flagField = cond.path("unlessFlagTrue").asText();
        if (flagField.isEmpty() || !readBooleanFlag(request, flagField)) {
            return false;
        }
        JsonNode marketsNode = cond.path("unlessFlagMarkets");
        if (!marketsNode.isArray() || marketsNode.isEmpty()) {
            return true;
        }
        List<String> reqMarkets = request.getTargetMarkets();
        if (reqMarkets == null || reqMarkets.isEmpty()) {
            return false;
        }
        for (JsonNode item : marketsNode) {
            if (containsMarket(reqMarkets, item.asText())) {
                return true;
            }
        }
        return false;
    }

    private boolean hasExemptEntitlement(JsonNode cond, ScanRequestDTO request) {
        String single = cond.path("unlessHasEntitlement").asText();
        if (!single.isEmpty() && hasEntitlement(request, single)) {
            return true;
        }
        JsonNode listNode = cond.path("unlessHasEntitlements");
        if (listNode.isArray()) {
            for (JsonNode item : listNode) {
                if (hasEntitlement(request, item.asText())) {
                    return true;
                }
            }
        }
        return false;
    }

    private Map<String, String> evalBooleanConfigConflict(
            JsonNode cond, ScanRequestDTO request, List<DetectedSdkVO> detectedSdks) {
        if (cond.has("forbiddenTrueFlag")) {
            return readBooleanFlag(request, cond.path("forbiddenTrueFlag").asText())
                    ? new HashMap<String, String>() : null;
        }
        if (cond.has("whenVerticalCategory") && cond.has("requireQuestionnaireTrue")) {
            boolean matchesVertical = hasVerticalCategory(request, cond.path("whenVerticalCategory").asText());
            boolean reqFlag = readBooleanFlag(request, cond.path("requireQuestionnaireTrue").asText());
            return (matchesVertical && !reqFlag) ? new HashMap<String, String>() : null;
        }
        if (cond.has("whenHasAnySdkCategory") && cond.has("requireQuestionnaireTrue")) {
            boolean matchesSdk = hasAnySdkCategory(detectedSdks, cond.path("whenHasAnySdkCategory"));
            boolean reqFlag = readBooleanFlag(request, cond.path("requireQuestionnaireTrue").asText());
            return (matchesSdk && !reqFlag) ? new HashMap<String, String>() : null;
        }
        if (cond.has("whenHasBackgroundLocation") && cond.has("requireQuestionnaireTrue")) {
            boolean hasBgLoc = hasBackgroundLocationUsage(request);
            boolean reqFlag = readBooleanFlag(request, cond.path("requireQuestionnaireTrue").asText());
            return (hasBgLoc && !reqFlag) ? new HashMap<String, String>() : null;
        }
        if (cond.has("whenQuestionnaireTrue") && cond.has("requireQuestionnaireTrue")) {
            boolean whenFlag = readBooleanFlag(request, cond.path("whenQuestionnaireTrue").asText());
            boolean reqFlag = readBooleanFlag(request, cond.path("requireQuestionnaireTrue").asText());
            return (whenFlag && !reqFlag) ? new HashMap<String, String>() : null;
        }
        if (cond.has("requireQuestionnaireTrue")) {
            boolean reqFlag = readBooleanFlag(request, cond.path("requireQuestionnaireTrue").asText());
            return !reqFlag ? new HashMap<String, String>() : null;
        }
        if (cond.has("hasSdkCode") && cond.has("forbiddenTrueConfigKey")) {
            if (hasSdkCode(detectedSdks, cond.path("hasSdkCode").asText())
                    && Boolean.TRUE.equals(request.getFacebookAutoLogAppEventsEnabled())) {
                return new HashMap<String, String>();
            }
            return null;
        }
        if (cond.has("forbiddenAdMobAppIdPrefix")) {
            String prefix = cond.path("forbiddenAdMobAppIdPrefix").asText();
            if (request.getAdMobAppId() != null && request.getAdMobAppId().trim().startsWith(prefix)) {
                return new HashMap<String, String>();
            }
        }
        return null;
    }

    private Map<String, String> evalForbiddenPermission(JsonNode cond, ScanRequestDTO request) {
        List<String> declared = request.getPermissions();
        if (declared == null || declared.isEmpty()) {
            return null;
        }
        List<String> matched = new ArrayList<String>();
        for (JsonNode permNode : cond.path("permissions")) {
            String target = permNode.asText();
            for (String p : declared) {
                if (target.equalsIgnoreCase(p)) {
                    matched.add(p);
                }
            }
        }
        if (matched.isEmpty()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("matchedPermissions", String.join(", ", matched));
        return params;
    }

    private Map<String, String> evalNativeLibCheck(JsonNode cond, ScanRequestDTO request) {
        boolean hasNative = Boolean.TRUE.equals(request.getHasNativeSoLibs())
                || (request.getNativeAbis() != null && !request.getNativeAbis().isEmpty());
        if (!hasNative) {
            return null;
        }
        if (cond.path("requireArm64WhenNativeLibsPresent").asBoolean(false)) {
            boolean hasArm64 = false;
            if (request.getNativeAbis() != null) {
                for (String abi : request.getNativeAbis()) {
                    if ("arm64-v8a".equalsIgnoreCase(abi)) {
                        hasArm64 = true;
                        break;
                    }
                }
            }
            return hasArm64 ? null : new HashMap<String, String>();
        }
        if (cond.path("warn16KbAlignmentWhenNativeLibsPresent").asBoolean(false)) {
            if (cond.path("skipWhenBinaryMode").asBoolean(false)
                    && "binary".equalsIgnoreCase(request.getInputMode())) {
                return null;
            }
            return new HashMap<String, String>();
        }
        return null;
    }

    private Map<String, String> evalAdIdPolicyCheck(
            JsonNode cond, ScanRequestDTO request, List<DetectedSdkVO> detectedSdks) {
        String adIdPerm = cond.path("adIdPermission").asText();
        boolean hasAdIdPerm = hasPermission(request, adIdPerm);
        if (Boolean.TRUE.equals(request.getTargetsChildrenUnder13()) && hasAdIdPerm) {
            return new HashMap<String, String>();
        }
        boolean hasAdNetwork = hasSdkCategory(detectedSdks, ComplianceEngineConstant.CATEGORY_AD_NETWORK);
        Integer targetSdk = request.getTargetSdkVersion();
        if (hasAdNetwork && !Boolean.TRUE.equals(request.getTargetsChildrenUnder13())
                && targetSdk != null && targetSdk >= 33 && !hasAdIdPerm) {
            return new HashMap<String, String>();
        }
        return null;
    }

    private Map<String, String> evalPlistDescriptionQuality(JsonNode cond, ScanRequestDTO request) {
        Map<String, String> keys = request.getManifestKeys();
        if (keys == null || keys.isEmpty()) {
            return null;
        }
        int minLen = cond.path("minLength").asInt(15);
        List<String> weakKeys = new ArrayList<String>();
        for (Map.Entry<String, String> entry : keys.entrySet()) {
            String key = entry.getKey();
            if (!key.startsWith("NS") || !key.endsWith("UsageDescription")) {
                continue;
            }
            String val = entry.getValue() == null ? "" : entry.getValue().trim();
            if ("detected".equalsIgnoreCase(val)) {
                continue;
            }
            if (val.length() < minLen || containsForbiddenWord(val, cond.path("forbiddenWords"))) {
                weakKeys.add(key);
            }
        }
        if (weakKeys.isEmpty()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("weakKeys", String.join(", ", weakKeys));
        return params;
    }

    private boolean containsForbiddenWord(String text, JsonNode words) {
        String lower = text.toLowerCase(Locale.ROOT);
        if (words != null && words.isArray()) {
            for (JsonNode w : words) {
                if (lower.contains(w.asText().toLowerCase(Locale.ROOT))) {
                    return true;
                }
            }
        }
        return false;
    }

    private Map<String, String> evalSchemeCheck(JsonNode cond, ScanRequestDTO request) {
        String onlyGoods = cond.path("onlyForGoodsType").asText();
        if (!onlyGoods.isEmpty() && !onlyGoods.equalsIgnoreCase(request.getBusinessGoodsType())) {
            return null;
        }
        String field = cond.path("checkField").asText();
        List<String> source = "backgroundModes".equals(field) ? request.getBackgroundModes() : request.getQuerySchemes();
        if (source == null || source.isEmpty()) {
            return null;
        }
        List<String> matched = new ArrayList<String>();
        for (JsonNode watched : cond.path("watchedValues")) {
            String target = watched.asText();
            for (String val : source) {
                if (target.equalsIgnoreCase(val) && !matched.contains(val)) {
                    matched.add(val);
                }
            }
        }
        if (matched.isEmpty()) {
            return null;
        }
        Map<String, String> params = new HashMap<String, String>();
        params.put("matchedValues", String.join(", ", matched));
        return params;
    }

    private Map<String, String> evalAppAdsTxtCrossCheck(
            ScanRequestDTO request, List<DetectedSdkVO> detectedSdks, AppAdsTxtProbeVO probeResult) {
        List<String> requiredDomains = collectRequiredAdDomains(detectedSdks);
        if (requiredDomains.isEmpty()) {
            return null;
        }
        if (probeResult == null) {
            if (request.getDeveloperDomain() == null || request.getDeveloperDomain().isBlank()) {
                Map<String, String> params = new HashMap<String, String>();
                params.put("domain", "yourdomain.com");
                params.put("missingDomains", String.join(", ", requiredDomains));
                return params;
            }
            return null;
        }
        boolean hasMissing = !probeResult.isAppAdsTxtReachable()
                || !probeResult.getMissingAdDomains().isEmpty()
                || probeResult.isRobotsTxtBlockingAppAds();
        if (!hasMissing) {
            return null;
        }
        List<String> missing = probeResult.getMissingAdDomains().isEmpty()
                ? requiredDomains : probeResult.getMissingAdDomains();
        Map<String, String> params = new HashMap<String, String>();
        params.put("domain", probeResult.getDomain() == null ? "yourdomain.com" : probeResult.getDomain());
        params.put("missingDomains", String.join(", ", missing));
        return params;
    }

    private Map<String, String> evalMissingSkAdNetwork(
            JsonNode cond, ScanRequestDTO request, List<DetectedSdkVO> detectedSdks) {
        if (!hasSdkCategory(detectedSdks, cond.path("hasSdkCategory").asText())) {
            return null;
        }
        String attKey = cond.path("requirePlistKey").asText();
        Map<String, String> keys = request.getManifestKeys();
        boolean missingAtt = !attKey.isEmpty()
                && (keys == null || !keys.containsKey(attKey) || keys.get(attKey) == null || keys.get(attKey).isBlank());
        if (missingAtt || hasMissingSkAdNetworks(request, detectedSdks)) {
            return new HashMap<String, String>();
        }
        return null;
    }

    private boolean hasMissingSkAdNetworks(ScanRequestDTO request, List<DetectedSdkVO> detectedSdks) {
        Set<String> present = new LinkedHashSet<String>();
        if (request.getSkadnetworkIds() != null) {
            for (String id : request.getSkadnetworkIds()) {
                if (id != null) {
                    present.add(id.trim().toLowerCase(Locale.ROOT));
                }
            }
        }
        for (DetectedSdkVO sdk : detectedSdks) {
            if (sdk.getSkadnetworkIds() == null) {
                continue;
            }
            for (String required : sdk.getSkadnetworkIds()) {
                if (!present.contains(required.toLowerCase(Locale.ROOT))) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean readBooleanFlag(ScanRequestDTO request, String fieldName) {
        if ("supportsAccountCreation".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getSupportsAccountCreation());
        }
        if ("hasAccountDeletionFlow".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasAccountDeletionFlow());
        }
        if ("hasMonetization".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasMonetization());
        }
        if ("hasDsaTraderVerified".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasDsaTraderVerified());
        }
        if ("targetsChildrenUnder13".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getTargetsChildrenUnder13());
        }
        if ("debuggable".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getDebuggable());
        }
        if ("usesCleartextTraffic".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getUsesCleartextTraffic());
        }
        if ("allowBackup".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getAllowBackup());
        }
        if ("atsAllowsArbitraryLoads".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getAtsAllowsArbitraryLoads());
        }
        if ("hasSubscriptionModel".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasSubscriptionModel());
        }
        if ("hasRestorePurchasesVerified".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasRestorePurchasesVerified());
        }
        if ("metaLduEnabled".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getMetaLduEnabled());
        }
        if ("hasUgcOrAiContent".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasUgcOrAiContent());
        }
        if ("hasContentModerationFlow".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasContentModerationFlow());
        }
        if ("usPrivacySignalConfigured".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getUsPrivacySignalConfigured());
        }
        if ("usesStoreKit1".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getUsesStoreKit1());
        }
        if ("hasAssnV2Configured".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasAssnV2Configured());
        }
        if ("hasEaaAccessibilityChecked".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasEaaAccessibilityChecked());
        }
        if ("isWebViewWrapper".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getIsWebViewWrapper());
        }
        if ("hasDemoAccountReady".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasDemoAccountReady());
        }
        if ("idfaCollectedAfterAtt".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getIdfaCollectedAfterAtt());
        }
        if ("isNewPersonalPlayAccount".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getIsNewPersonalPlayAccount());
        }
        if ("hasAiDataSharingDisclosure".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasAiDataSharingDisclosure());
        }
        if ("requiresLoginWithoutGuestMode".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getRequiresLoginWithoutGuestMode());
        }
        if ("iosIconHasAlphaChannel".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getIosIconHasAlphaChannel());
        }
        if ("hasProminentDisclosure".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasProminentDisclosure());
        }
        if ("hasMiniAppsOrDynamicCode".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasMiniAppsOrDynamicCode());
        }
        if ("hasMiniAppComplianceReady".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasMiniAppComplianceReady());
        }
        if ("hasAgeRestrictedContent".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasAgeRestrictedContent());
        }
        if ("hasAgeAssuranceReady".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasAgeAssuranceReady());
        }
        if ("hasEuAiActCompliance".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasEuAiActCompliance());
        }
        if ("hasUkAadcCompliance".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasUkAadcCompliance());
        }
        if ("hasWaMhmdaCompliance".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasWaMhmdaCompliance());
        }
        if ("hasBrLgpdCompliance".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasBrLgpdCompliance());
        }
        if ("hasJpAppiCompliance".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasJpAppiCompliance());
        }
        if ("hasSeaPdpaCompliance".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasSeaPdpaCompliance());
        }
        if ("hasKrPipaCompliance".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasKrPipaCompliance());
        }
        if ("hasInDpdpCompliance".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasInDpdpCompliance());
        }
        if ("hasSaPdplCompliance".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasSaPdplCompliance());
        }
        if ("hasGoogleExternalBillingDeclared".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasGoogleExternalBillingDeclared());
        }
        if ("hasSca3ds2Verified".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasSca3ds2Verified());
        }
        if ("hasXDeveloperPolicyCompliance".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasXDeveloperPolicyCompliance());
        }
        return readGlobalPolicyFlag(request, fieldName);
    }

    private boolean readGlobalPolicyFlag(ScanRequestDTO request, String fieldName) {
        if ("hasCaPipedaCompliance".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasCaPipedaCompliance());
        }
        if ("hasAuPrivacyActCompliance".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasAuPrivacyActCompliance());
        }
        if ("hasAePdplCompliance".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasAePdplCompliance());
        }
        if ("hasChFadpCompliance".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasChFadpCompliance());
        }
        if ("hasUsGpcSignalSupport".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasUsGpcSignalSupport());
        }
        if ("hasUkOnlineSafetyCompliance".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasUkOnlineSafetyCompliance());
        }
        if ("hasEuDataActCompliance".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasEuDataActCompliance());
        }
        if ("hasPlayCsaeCompliance".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasPlayCsaeCompliance());
        }
        if ("hasParentalGateVerified".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasParentalGateVerified());
        }
        if ("hasLootBoxOddsDisclosed".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasLootBoxOddsDisclosed());
        }
        return readStorePolicyFlag(request, fieldName);
    }

    private boolean readStorePolicyFlag(ScanRequestDTO request, String fieldName) {
        if ("hasSubscriptionCancelTransparency".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasSubscriptionCancelTransparency());
        }
        if ("hasBackgroundLocationDisclaimer".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasBackgroundLocationDisclaimer());
        }
        if ("hasPlayDataSafetySynced".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasPlayDataSafetySynced());
        }
        if ("hasAppleNutritionLabelSynced".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasAppleNutritionLabelSynced());
        }
        if ("hasRefundPolicyUrlReady".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasRefundPolicyUrlReady());
        }
        if ("hasAdExperiencePolicyVerified".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasAdExperiencePolicyVerified());
        }
        if ("hasPlayFamiliesAgeScreen".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasPlayFamiliesAgeScreen());
        }
        if ("hasCryptoLicenseVerified".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasCryptoLicenseVerified());
        }
        if ("hasFinancialAprDisclosed".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasFinancialAprDisclosed());
        }
        if ("hasMedicalDisclaimerReady".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasMedicalDisclaimerReady());
        }
        if ("hasAccountDeletionWebUrl".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasAccountDeletionWebUrl());
        }
        if ("hasIapProductsSubmittedVerified".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasIapProductsSubmittedVerified());
        }
        if ("requiresPushNotificationToUse".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getRequiresPushNotificationToUse());
        }
        if ("blocksAppWhenPermissionDenied".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getBlocksAppWhenPermissionDenied());
        }
        if ("declaresIpadSupport".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getDeclaresIpadSupport());
        }
        if ("hasIpadLayoutVerified".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasIpadLayoutVerified());
        }
        if ("hasPlayAccountHoldVerified".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasPlayAccountHoldVerified());
        }
        if ("hasIncentivizedReviewOrDeceptiveAds".equals(fieldName)) {
            return Boolean.TRUE.equals(request.getHasIncentivizedReviewOrDeceptiveAds());
        }
        return false;
    }

    private boolean hasBackgroundLocationUsage(ScanRequestDTO request) {
        if (hasPermission(request, "android.permission.ACCESS_BACKGROUND_LOCATION")) {
            return true;
        }
        if (request.getBackgroundModes() != null) {
            for (String mode : request.getBackgroundModes()) {
                if ("location".equalsIgnoreCase(mode)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean hasVerticalCategory(ScanRequestDTO request, String targetCategory) {
        if (targetCategory == null || targetCategory.isBlank()) {
            return false;
        }
        if (request.getVerticalCategories() != null) {
            for (String v : request.getVerticalCategories()) {
                if (targetCategory.equalsIgnoreCase(v)) {
                    return true;
                }
            }
        }
        if ("HEALTH".equalsIgnoreCase(targetCategory) && request.getPermissions() != null) {
            for (String perm : request.getPermissions()) {
                if (perm != null && perm.toLowerCase(Locale.ROOT).startsWith("android.permission.health.")) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean hasPermission(ScanRequestDTO request, String permission) {
        if (request.getPermissions() == null) {
            return false;
        }
        for (String p : request.getPermissions()) {
            if (permission.equalsIgnoreCase(p)) {
                return true;
            }
        }
        return false;
    }

    private boolean hasSdkCategory(List<DetectedSdkVO> sdks, String category) {
        for (DetectedSdkVO sdk : sdks) {
            if (category.equalsIgnoreCase(sdk.getSdkCategory())) {
                return true;
            }
        }
        return false;
    }

    private boolean hasSdkCode(List<DetectedSdkVO> sdks, String code) {
        for (DetectedSdkVO sdk : sdks) {
            if (code.equalsIgnoreCase(sdk.getSdkCode())) {
                return true;
            }
        }
        return false;
    }

    private boolean hasAnySdkCode(List<DetectedSdkVO> sdks, JsonNode codeArray) {
        if (codeArray == null || !codeArray.isArray()) {
            return false;
        }
        for (JsonNode node : codeArray) {
            if (hasSdkCode(sdks, node.asText())) {
                return true;
            }
        }
        return false;
    }

    private List<String> findSdkNamesByCategory(List<DetectedSdkVO> sdks, String category) {
        List<String> names = new ArrayList<String>();
        for (DetectedSdkVO sdk : sdks) {
            if (category.equalsIgnoreCase(sdk.getSdkCategory())) {
                names.add(sdk.getSdkName());
            }
        }
        return names;
    }

    private List<String> collectRequiredAdDomains(List<DetectedSdkVO> sdks) {
        Set<String> domains = new LinkedHashSet<String>();
        for (DetectedSdkVO sdk : sdks) {
            if (sdk.getAppAdsTxtDomain() != null && !sdk.getAppAdsTxtDomain().isBlank()) {
                domains.add(sdk.getAppAdsTxtDomain());
            }
        }
        return new ArrayList<String>(domains);
    }

    private boolean hasEntitlement(ScanRequestDTO request, String entitlement) {
        if (request.getEntitlements() == null) {
            return false;
        }
        for (String item : request.getEntitlements()) {
            if (entitlement.equalsIgnoreCase(item)) {
                return true;
            }
        }
        return false;
    }

    private ComplianceFindingVO renderItem(
            RuleDefinitionModel rule,
            Map<String, String> params,
            String status,
            RuleEngineSnapshot snapshot,
            String locale) {
        ComplianceFindingVO vo = new ComplianceFindingVO();
        vo.setRuleCode(rule.getRuleCode());
        vo.setSeoSlug(rule.getSeoSlug());
        vo.setPillar(rule.getPillar());
        vo.setSeverity(rule.getSeverity());
        vo.setStatus(status);
        vo.setGuidelineRef(rule.getGuidelineRef());
        vo.setOfficialDocUrl(rule.getOfficialDocUrl());
        vo.setFreePreview(rule.getFreePreview());
        vo.setParams(params);
        RuleI18nModel i18n = snapshot.resolveI18n(rule.getId(), locale);
        if (i18n != null) {
            String rawTitle = applyTemplate(i18n.getTitle(), params);
            vo.setTitle(cleanUnresolvedPlaceholders(rawTitle));
            vo.setSummary(cleanUnresolvedPlaceholders(applyTemplate(i18n.getSummary(), params)));
            vo.setRemediationStepsMd(applyTemplate(i18n.getRemediationStepsMd(), params));
            vo.setAppealHint(applyTemplate(i18n.getAppealHint(), params));
        } else {
            vo.setTitle(rule.getRuleCode());
        }
        return vo;
    }

    private String applyTemplate(String text, Map<String, String> params) {
        if (text == null || params == null || params.isEmpty()) {
            return text;
        }
        String rendered = text;
        for (Map.Entry<String, String> entry : params.entrySet()) {
            rendered = rendered.replace("{{" + entry.getKey() + "}}", entry.getValue());
        }
        return rendered;
    }

    private String cleanUnresolvedPlaceholders(String text) {
        if (text == null) {
            return null;
        }
        return text.replaceAll("\\s*[（(]\\{\\{[^}]+\\}\\}[）)]", "").replaceAll("\\{\\{[^}]+\\}\\}", "");
    }

    @Getter
    public static final class EvaluationResult {
        private final List<ComplianceFindingVO> findings;
        private final List<ComplianceFindingVO> passedChecks;
        private final List<ComplianceFindingVO> skippedChecks;

        public EvaluationResult(
                List<ComplianceFindingVO> findings,
                List<ComplianceFindingVO> passedChecks,
                List<ComplianceFindingVO> skippedChecks) {
            this.findings = findings;
            this.passedChecks = passedChecks;
            this.skippedChecks = skippedChecks;
        }
    }
}
