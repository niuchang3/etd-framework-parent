package org.etd.compliance.engine.core;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.etd.compliance.engine.config.ComplianceProbeProperties;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.controller.dto.ScanRequestDTO;
import org.etd.compliance.engine.controller.vo.AppAdsTxtProbeVO;
import org.etd.compliance.engine.controller.vo.ArtifactsBundleVO;
import org.etd.compliance.engine.controller.vo.ComplianceFindingVO;
import org.etd.compliance.engine.controller.vo.DetectedSdkVO;
import org.etd.compliance.engine.model.RuleCategoryModel;
import org.etd.compliance.engine.model.RuleDefinitionModel;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.model.RuleI18nModel;
import org.etd.compliance.engine.model.SdkCatalogModel;
import org.etd.compliance.engine.model.TrademarkCatalogModel;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/** 真实加载 compliance.sql 与 compliance_data.sql，回归校验全量 71 个 SDK 与 100 条规则的一致性。 */
class ComplianceSqlCatalogConsistencyTest {

    private static final TypeReference<Map<String, List<String>>> MAP_STRING_LIST_TYPE =
            new TypeReference<Map<String, List<String>>>() { };
    private static final TypeReference<Map<String, String>> MAP_STRING_TYPE =
            new TypeReference<Map<String, String>>() { };
    private static final TypeReference<List<String>> LIST_STRING_TYPE =
            new TypeReference<List<String>>() { };

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final SdkFingerprintMatcher matcher = new SdkFingerprintMatcher();
    private final ComplianceRuleEngine ruleEngine = new ComplianceRuleEngine();
    private final ArtifactGenerator artifactGenerator = new ArtifactGenerator();

    @Test
    void shouldLoadAllSqlCatalogAndValidateEveryRuleEvaluatorAndFlagField() throws Exception {
        try (Connection conn = openH2WithComplianceSql()) {
            RuleEngineSnapshot snapshot = buildSnapshotFromDatabase(conn);

            Assertions.assertTrue(snapshot.getSdks().size() >= 84, "SDK 目录应至少包含 84 个");
            Assertions.assertTrue(snapshot.getCategories().size() >= 5, "场景分类治理表应至少包含 5 个分类");
            Assertions.assertTrue(snapshot.getRules().size() >= 217, "规则定义应至少包含 217 条纯出海规则");
            Assertions.assertTrue(snapshot.getTrademarks().size() >= 50, "商标风控目录应至少包含 50 个海外高危品牌");

            Set<String> validCategoryCodes = new HashSet<String>();
            for (RuleCategoryModel cat : snapshot.getCategories()) {
                validCategoryCodes.add(cat.getCategoryCode());
            }

            Set<String> supportedEvaluators = collectSupportedEvaluators();
            List<String> invalidEvaluators = new ArrayList<String>();
            List<String> invalidBooleanFields = new ArrayList<String>();
            List<String> missingI18nRules = new ArrayList<String>();
            List<String> orphanCategoryRules = new ArrayList<String>();

            for (RuleDefinitionModel rule : snapshot.getRules()) {
                if (!validCategoryCodes.contains(rule.getPillar())) {
                    orphanCategoryRules.add(rule.getRuleCode() + ":" + rule.getPillar());
                }
                if (!supportedEvaluators.contains(rule.getEvaluatorType())) {
                    invalidEvaluators.add(rule.getRuleCode() + ":" + rule.getEvaluatorType());
                }
                checkConditionBooleanFlags(rule, invalidBooleanFields);
                checkBilingualI18n(rule, snapshot, missingI18nRules);
            }

            Assertions.assertTrue(orphanCategoryRules.isEmpty(), "存在未在分类治理表注册的规则 pillar: " + orphanCategoryRules);
            Assertions.assertTrue(invalidEvaluators.isEmpty(), "存在未实现的评估器: " + invalidEvaluators);
            Assertions.assertTrue(invalidBooleanFields.isEmpty(), "存在未注册的布尔问卷字段: " + invalidBooleanFields);
            Assertions.assertTrue(missingI18nRules.isEmpty(), "存在缺失中英文文案的规则: " + missingI18nRules);

            runRealSnapshotRegressionScans(snapshot);
        }
    }

    private void runRealSnapshotRegressionScans(RuleEngineSnapshot snapshot) {
        ScanRequestDTO iosReq = new ScanRequestDTO();
        iosReq.setPlatform(ComplianceEngineConstant.PLATFORM_IOS);
        iosReq.setAppIdentifier("com.demo.real.ios");
        iosReq.setTargetMarkets(Arrays.asList("US", "EEA"));
        iosReq.setBusinessGoodsType(ComplianceEngineConstant.GOODS_DIGITAL);
        iosReq.setHasPrivacyManifest(Boolean.FALSE);
        iosReq.setRawDependencies(Arrays.asList("GoogleMobileAds:11.0.0", "StripePaymentSheet:23.0.0"));
        iosReq.setBinaryHygieneFlags(Collections.singletonList("IOS_UIWEBVIEW_REMNANT:UIWebView symbol"));
        iosReq.setSkipDomainProbe(Boolean.TRUE);

        SdkFingerprintMatcher.MatchResult iosMatch =
                matcher.match(iosReq.getPlatform(), iosReq.getRawDependencies(), snapshot);
        List<String> iosSdkCodes = iosMatch.getDetectedSdks().stream().map(DetectedSdkVO::getSdkCode).toList();
        Assertions.assertTrue(iosSdkCodes.contains("google_admob"));
        Assertions.assertTrue(iosSdkCodes.contains("stripe_sdk"));

        ComplianceRuleEngine.EvaluationResult iosEval =
                ruleEngine.evaluate(iosReq, iosMatch.getDetectedSdks(), null, snapshot, "zh");
        List<String> iosHitCodes = iosEval.getFindings().stream().map(ComplianceFindingVO::getRuleCode).toList();
        Assertions.assertTrue(iosHitCodes.contains("PAY_APPLE_311_CONFLICT"));
        Assertions.assertTrue(iosHitCodes.contains("STORE_IOS_PRIVACY_MANIFEST_MISSING"));
        Assertions.assertTrue(iosHitCodes.contains("AD_EEA_CONSENT_MODE_V2_MISSING"));
        Assertions.assertTrue(iosHitCodes.contains("IOS_UIWEBVIEW_REMNANT"));

        ArtifactsBundleVO artifacts = artifactGenerator.generate(iosReq, iosMatch.getDetectedSdks(), snapshot);
        Assertions.assertTrue(artifacts.getApplePrivacyManifestXml().contains("NSPrivacyCollectedDataTypes"));
        Assertions.assertTrue(artifacts.getGoogleDataSafetyCsv().contains("PSL_DATA_COLLECTION_COLLECTS_PERSONAL_DATA"));

        ScanRequestDTO androidReq = new ScanRequestDTO();
        androidReq.setPlatform(ComplianceEngineConstant.PLATFORM_ANDROID);
        androidReq.setAppIdentifier("com.demo.real.android");
        androidReq.setTargetSdkVersion(33);
        androidReq.setTargetMarkets(Arrays.asList("GLOBAL", "EEA"));
        androidReq.setDebuggable(Boolean.TRUE);
        androidReq.setSkipDomainProbe(Boolean.TRUE);
        androidReq.setRawDependencies(Collections.singletonList("com.google.android.gms.ads.:22.0.0"));

        SdkFingerprintMatcher.MatchResult androidMatch =
                matcher.match(androidReq.getPlatform(), androidReq.getRawDependencies(), snapshot);
        ComplianceRuleEngine.EvaluationResult androidEval =
                ruleEngine.evaluate(androidReq, androidMatch.getDetectedSdks(), null, snapshot, "en");
        List<String> androidHitCodes =
                androidEval.getFindings().stream().map(ComplianceFindingVO::getRuleCode).toList();
        Assertions.assertTrue(androidHitCodes.contains("STORE_ANDROID_TARGET_SDK_LOW"));
        Assertions.assertTrue(androidHitCodes.contains("ANDROID_DEBUGGABLE_ENABLED"));

        verifyOfficialAlignmentFixes(snapshot);
    }

    private void verifyOfficialAlignmentFixes(RuleEngineSnapshot snapshot) {
        // 1. 普通 US App（非 HEALTH）不应误报 WA MHMDA；HEALTH 行业才触发
        ScanRequestDTO usNormal = new ScanRequestDTO();
        usNormal.setPlatform(ComplianceEngineConstant.PLATFORM_IOS);
        usNormal.setAppIdentifier("com.demo.usnormal");
        usNormal.setTargetMarkets(Collections.singletonList("US"));
        usNormal.setSupportsAccountCreation(Boolean.TRUE);
        usNormal.setSkipDomainProbe(Boolean.TRUE);
        ComplianceRuleEngine.EvaluationResult usNormalEval =
                ruleEngine.evaluate(usNormal, Collections.emptyList(), null, snapshot, "zh");
        List<String> usNormalCodes = usNormalEval.getFindings().stream().map(ComplianceFindingVO::getRuleCode).toList();
        Assertions.assertFalse(usNormalCodes.contains("PRIVACY_US_WA_MHMDA_HEALTH"));

        usNormal.setVerticalCategories(Collections.singletonList("HEALTH"));
        ComplianceRuleEngine.EvaluationResult usHealthEval =
                ruleEngine.evaluate(usNormal, Collections.emptyList(), null, snapshot, "zh");
        List<String> usHealthCodes = usHealthEval.getFindings().stream().map(ComplianceFindingVO::getRuleCode).toList();
        Assertions.assertTrue(usHealthCodes.contains("PRIVACY_US_WA_MHMDA_HEALTH"));

        // 3. Google Play 外部支付已报备（EEA）应豁免 PAY_GOOGLE_DIGITAL_GOODS_CONFLICT
        ScanRequestDTO androidExtPay = new ScanRequestDTO();
        androidExtPay.setPlatform(ComplianceEngineConstant.PLATFORM_ANDROID);
        androidExtPay.setAppIdentifier("com.demo.extpay");
        androidExtPay.setTargetMarkets(Collections.singletonList("EEA"));
        androidExtPay.setBusinessGoodsType(ComplianceEngineConstant.GOODS_DIGITAL);
        androidExtPay.setHasGoogleExternalBillingDeclared(Boolean.TRUE);
        androidExtPay.setRawDependencies(Collections.singletonList("com.stripe.android."));
        androidExtPay.setSkipDomainProbe(Boolean.TRUE);
        SdkFingerprintMatcher.MatchResult stripeMatch =
                matcher.match(androidExtPay.getPlatform(), androidExtPay.getRawDependencies(), snapshot);
        ComplianceRuleEngine.EvaluationResult extPayEval =
                ruleEngine.evaluate(androidExtPay, stripeMatch.getDetectedSdks(), null, snapshot, "zh");
        List<String> extPayCodes = extPayEval.getFindings().stream().map(ComplianceFindingVO::getRuleCode).toList();
        Assertions.assertFalse(extPayCodes.contains("PAY_GOOGLE_DIGITAL_GOODS_CONFLICT"));

        // 4. Android FGS 类型与细分权限不匹配（声明 location 但只给了 DATA_SYNC）应命中
        ScanRequestDTO fgsMismatch = new ScanRequestDTO();
        fgsMismatch.setPlatform(ComplianceEngineConstant.PLATFORM_ANDROID);
        fgsMismatch.setAppIdentifier("com.demo.fgsmismatch");
        fgsMismatch.setPermissions(Arrays.asList(
                "android.permission.FOREGROUND_SERVICE",
                "android.permission.FOREGROUND_SERVICE_DATA_SYNC"));
        fgsMismatch.setForegroundServiceTypes(Collections.singletonList("location"));
        fgsMismatch.setSkipDomainProbe(Boolean.TRUE);
        ComplianceRuleEngine.EvaluationResult fgsEval =
                ruleEngine.evaluate(fgsMismatch, Collections.emptyList(), null, snapshot, "zh");
        List<String> fgsCodes = fgsEval.getFindings().stream().map(ComplianceFindingVO::getRuleCode).toList();
        Assertions.assertTrue(fgsCodes.contains("ANDROID_FGS_TYPE_MISMATCH"));

        // 5. robots.txt Allow: /app-ads.txt 应豁免 Disallow: /
        ComplianceProbeProperties probeProps = new ComplianceProbeProperties();
        DomainComplianceProber prober = new DomainComplianceProber(probeProps);
        Assertions.assertFalse(prober.isRobotsBlockingAppAds("User-agent: *\nDisallow: /\nAllow: /app-ads.txt\n"));
        Assertions.assertTrue(prober.isRobotsBlockingAppAds("User-agent: *\nDisallow: /\n"));

        // 6. ITMS-90683 缺失 Purpose String 与主二进制 Required Reason API 命中
        ScanRequestDTO iosBinaryCheck = new ScanRequestDTO();
        iosBinaryCheck.setPlatform(ComplianceEngineConstant.PLATFORM_IOS);
        iosBinaryCheck.setAppIdentifier("com.demo.iosbin");
        iosBinaryCheck.setHasPrivacyManifest(Boolean.TRUE);
        iosBinaryCheck.setMissingPurposeStrings(Collections.singletonList("NSCameraUsageDescription"));
        iosBinaryCheck.setDetectedRequiredReasonApis(
                Collections.singletonList("NSPrivacyAccessedAPICategoryUserDefaults"));
        iosBinaryCheck.setSkipDomainProbe(Boolean.TRUE);
        ComplianceRuleEngine.EvaluationResult iosBinEval =
                ruleEngine.evaluate(iosBinaryCheck, Collections.emptyList(), null, snapshot, "zh");
        List<String> iosBinCodes = iosBinEval.getFindings().stream().map(ComplianceFindingVO::getRuleCode).toList();
        Assertions.assertTrue(iosBinCodes.contains("IOS_ITMS_90683_MISSING_PURPOSE_STRING"));
        Assertions.assertTrue(iosBinCodes.contains("STORE_IOS_REQUIRED_REASON_API_MISSING"));

        // 7. Google Play SMS/Call Log 新增受限权限 WRITE_CALL_LOG 命中
        ScanRequestDTO androidCallLog = new ScanRequestDTO();
        androidCallLog.setPlatform(ComplianceEngineConstant.PLATFORM_ANDROID);
        androidCallLog.setAppIdentifier("com.demo.calllog");
        androidCallLog.setPermissions(Collections.singletonList("android.permission.WRITE_CALL_LOG"));
        androidCallLog.setSkipDomainProbe(Boolean.TRUE);
        ComplianceRuleEngine.EvaluationResult callLogEval =
                ruleEngine.evaluate(androidCallLog, Collections.emptyList(), null, snapshot, "zh");
        List<String> callLogCodes = callLogEval.getFindings().stream().map(ComplianceFindingVO::getRuleCode).toList();
        Assertions.assertTrue(callLogCodes.contains("PERM_ANDROID_SMS_CALL_LOG"));

        // 8. Adyen 三方支付识别 + PCI-DSS v4.0.1 明文传输 BLOCKER + EEA 3DS2/SCA 提醒
        ScanRequestDTO adyenReq = new ScanRequestDTO();
        adyenReq.setPlatform(ComplianceEngineConstant.PLATFORM_ANDROID);
        adyenReq.setAppIdentifier("com.demo.adyen");
        adyenReq.setTargetMarkets(Collections.singletonList("EEA"));
        adyenReq.setBusinessGoodsType(ComplianceEngineConstant.GOODS_PHYSICAL);
        adyenReq.setUsesCleartextTraffic(Boolean.TRUE);
        adyenReq.setHasSca3ds2Verified(Boolean.FALSE);
        adyenReq.setRawDependencies(Collections.singletonList("com.adyen.checkout.:5.7.0"));
        adyenReq.setSkipDomainProbe(Boolean.TRUE);
        SdkFingerprintMatcher.MatchResult adyenMatch =
                matcher.match(adyenReq.getPlatform(), adyenReq.getRawDependencies(), snapshot);
        ComplianceRuleEngine.EvaluationResult adyenEval =
                ruleEngine.evaluate(adyenReq, adyenMatch.getDetectedSdks(), null, snapshot, "zh");
        List<String> adyenCodes = adyenEval.getFindings().stream().map(ComplianceFindingVO::getRuleCode).toList();
        Assertions.assertTrue(adyenCodes.contains("PAY_PCI_DSS_V4_TRANSPORT_SECURITY"));
        Assertions.assertTrue(adyenCodes.contains("PAY_EEA_UK_SCA_3DS2_REQUIRED"));

        // 9. 瑞士 (CH) 接入 ironSource LevelPlay 无 CMP 应触发 AD_EEA_CONSENT_MODE_V2_MISSING
        ScanRequestDTO chAdReq = new ScanRequestDTO();
        chAdReq.setPlatform(ComplianceEngineConstant.PLATFORM_IOS);
        chAdReq.setAppIdentifier("com.demo.chads");
        chAdReq.setTargetMarkets(Collections.singletonList("CH"));
        chAdReq.setRawDependencies(Collections.singletonList("IronSource:8.4.0"));
        chAdReq.setSkipDomainProbe(Boolean.TRUE);
        SdkFingerprintMatcher.MatchResult chMatch =
                matcher.match(chAdReq.getPlatform(), chAdReq.getRawDependencies(), snapshot);
        ComplianceRuleEngine.EvaluationResult chEval =
                ruleEngine.evaluate(chAdReq, chMatch.getDetectedSdks(), null, snapshot, "zh");
        List<String> chCodes = chEval.getFindings().stream().map(ComplianceFindingVO::getRuleCode).toList();
        Assertions.assertTrue(chCodes.contains("AD_EEA_CONSENT_MODE_V2_MISSING"));

        // 10. IAB app-ads.txt 仅接受合法 DIRECT / RESELLER 关系行
        Set<String> parsedDomains = prober.extractAuthorizedDomains(
                "google.com, pub-1234567890123456, DIRECT, f08c47fec0942fa0\ninvalid.com, pub-999, UNKNOWN_REL\n");
        Assertions.assertTrue(parsedDomains.contains("google.com"));
        Assertions.assertFalse(parsedDomains.contains("invalid.com"));

        // 11. 商店元数据商标冒充检测：One UI 图标包应命中，安全兼容描述豁免，TITLE_ONLY 词仅在标题命中
        verifyTrademarkAndPromotionalChecks(snapshot);

        // 12. 社区高频封号风控规则：广告 SDK 反模式、审核变脸开关、DDA 11.4 主体一致性、投放落地页与文案
        verifyCommunityBanRiskRules(snapshot);

        // 13. Apple & Google 全量缺口补齐规则回归（2.1(b)、2.5.2、1.5、IPv6、HealthKit、代理黑名单 SDK、Billing 最低版本等）
        verifyStoreGapClosureRules(snapshot);
    }

    private void verifyTrademarkAndPromotionalChecks(RuleEngineSnapshot snapshot) {
        ScanRequestDTO oneUiPack = new ScanRequestDTO();
        oneUiPack.setPlatform(ComplianceEngineConstant.PLATFORM_ANDROID);
        oneUiPack.setAppIdentifier("com.indie.minimal.icons");
        oneUiPack.setStoreTitle("Minimal Icon Pack");
        oneUiPack.setStoreDescriptionText("Bring fresh One UI icon pack style to your home screen.");
        oneUiPack.setSkipDomainProbe(Boolean.TRUE);
        ComplianceRuleEngine.EvaluationResult oneUiEval =
                ruleEngine.evaluate(oneUiPack, Collections.emptyList(), null, snapshot, "zh");
        List<String> oneUiCodes = oneUiEval.getFindings().stream().map(ComplianceFindingVO::getRuleCode).toList();
        Assertions.assertTrue(oneUiCodes.contains("STORE_METADATA_TRADEMARK_IMPERSONATION"));

        ScanRequestDTO safeCompat = new ScanRequestDTO();
        safeCompat.setPlatform(ComplianceEngineConstant.PLATFORM_ANDROID);
        safeCompat.setAppIdentifier("com.indie.clean.icons");
        safeCompat.setStoreTitle("Clean Vector Icons");
        safeCompat.setStoreDescriptionText("High pixel density vector icons compatible with Samsung devices.");
        safeCompat.setSkipDomainProbe(Boolean.TRUE);
        ComplianceRuleEngine.EvaluationResult safeEval =
                ruleEngine.evaluate(safeCompat, Collections.emptyList(), null, snapshot, "zh");
        List<String> safeCodes = safeEval.getFindings().stream().map(ComplianceFindingVO::getRuleCode).toList();
        Assertions.assertFalse(safeCodes.contains("STORE_METADATA_TRADEMARK_IMPERSONATION"));

        ScanRequestDTO promoTitle = new ScanRequestDTO();
        promoTitle.setPlatform(ComplianceEngineConstant.PLATFORM_ANDROID);
        promoTitle.setAppIdentifier("com.indie.promo.app");
        promoTitle.setStoreTitle("Pixel Launcher #1 Best App Official");
        promoTitle.setSkipDomainProbe(Boolean.TRUE);
        ComplianceRuleEngine.EvaluationResult promoEval =
                ruleEngine.evaluate(promoTitle, Collections.emptyList(), null, snapshot, "en");
        List<String> promoCodes = promoEval.getFindings().stream().map(ComplianceFindingVO::getRuleCode).toList();
        Assertions.assertTrue(promoCodes.contains("STORE_METADATA_TRADEMARK_IMPERSONATION"));
        Assertions.assertTrue(promoCodes.contains("STORE_METADATA_PROMOTIONAL_SPAM"));
    }

    private void verifyCommunityBanRiskRules(RuleEngineSnapshot snapshot) {
        ScanRequestDTO adAntiPatternReq = new ScanRequestDTO();
        adAntiPatternReq.setPlatform(ComplianceEngineConstant.PLATFORM_ANDROID);
        adAntiPatternReq.setAppIdentifier("com.demo.adban");
        adAntiPatternReq.setRawDependencies(Collections.singletonList("com.google.android.gms.ads.:24.0.0"));
        adAntiPatternReq.setBinaryHygieneFlags(Arrays.asList(
                "AD_FAILED_RETRY_LOOP:onAdFailedToLoad -> loadAd()",
                "AD_SDK_INIT_BEFORE_CONSENT:MobileAds.initialize in Application.onCreate",
                "AD_BACKGROUND_REQUEST_OR_SHOW:WorkManager ad preload",
                "REMOTE_CONFIG_REVIEW_SWITCH:is_in_review_mode hides paywall"));
        adAntiPatternReq.setDeveloperEntityName("Acme Studio LLC");
        adAntiPatternReq.setDeveloperContactEmail("support@acme.example");
        adAntiPatternReq.setAdLandingPageUrl("https://promo.acme.example/offer");
        adAntiPatternReq.setAdCopyText("Get rich quick with our 100% guaranteed results!");
        adAntiPatternReq.setSkipDomainProbe(Boolean.FALSE);

        SdkFingerprintMatcher.MatchResult adMatch =
                matcher.match(adAntiPatternReq.getPlatform(), adAntiPatternReq.getRawDependencies(), snapshot);

        AppAdsTxtProbeVO mockProbe = new AppAdsTxtProbeVO();
        mockProbe.setPrivacyPolicyReachable(true);
        mockProbe.setPrivacyPolicyMissingEntityInfo(Collections.singletonList("entity:Acme Studio LLC"));
        mockProbe.setAdLandingPageHttps(true);
        mockProbe.setAdLandingPageReachable(true);
        mockProbe.setAdLandingPageRedirectCount(3);
        mockProbe.setAdLandingPageCrossDomainRedirect(true);
        mockProbe.setAdLandingPageFinalUrl("https://other-domain.example/landing");
        mockProbe.setAdLandingPageMissingElements(Collections.singletonList("privacy_policy"));

        ComplianceRuleEngine.EvaluationResult eval =
                ruleEngine.evaluate(adAntiPatternReq, adMatch.getDetectedSdks(), mockProbe, snapshot, "zh");
        List<String> hitCodes = eval.getFindings().stream().map(ComplianceFindingVO::getRuleCode).toList();
        Assertions.assertTrue(hitCodes.contains("AD_FAILED_RETRY_LOOP"));
        Assertions.assertTrue(hitCodes.contains("AD_SDK_INIT_BEFORE_CONSENT"));
        Assertions.assertTrue(hitCodes.contains("AD_BACKGROUND_REQUEST_OR_SHOW"));
        Assertions.assertTrue(hitCodes.contains("STORE_REMOTE_CONFIG_REVIEW_SWITCH"));
        Assertions.assertTrue(hitCodes.contains("STORE_DDA_114_ENTITY_CONSISTENCY"));
        Assertions.assertTrue(hitCodes.contains("AD_LANDING_PAGE_COMPLIANCE"));
        Assertions.assertTrue(hitCodes.contains("AD_COPY_POLICY_VIOLATION"));

        ComplianceProbeProperties probeProps = new ComplianceProbeProperties();
        DomainComplianceProber prober = new DomainComplianceProber(probeProps);
        String policyHtml = "<html><body><h1>Privacy Policy</h1>"
                + "<p>This privacy policy describes how Acme Studio LLC collects and processes personal data "
                + "across mobile applications and services. For privacy inquiries contact legal@acme.example "
                + "or review our full data retention and user rights notice below.</p></body></html>";
        List<String> missingEntity = prober.findMissingEntityInfoInPolicy(
                policyHtml, "Acme Studio LLC", "support@acme.example");
        Assertions.assertEquals(Collections.singletonList("email:support@acme.example"), missingEntity);

        Assertions.assertTrue(prober.isCrossRootDomainRedirect("ads.acme.com", "https://tracker.other.net/go"));
        Assertions.assertFalse(prober.isCrossRootDomainRedirect("ads.acme.com", "https://www.acme.com/app"));

        String bareLandingHtml = "<html><body><h1>Special Limited Time Offer</h1>"
                + "<p>Download our brand new application right now to enjoy exclusive features and fast "
                + "onboarding on your mobile device with instant access and zero setup complexity.</p></body></html>";
        List<String> missingLanding = prober.findMissingLandingPageElements(bareLandingHtml);
        Assertions.assertTrue(missingLanding.contains("privacy_policy"));
        Assertions.assertTrue(missingLanding.contains("contact_info"));
    }

    private void verifyStoreGapClosureRules(RuleEngineSnapshot snapshot) {
        // Apple 缺口规则回归
        ScanRequestDTO iosReq = new ScanRequestDTO();
        iosReq.setPlatform(ComplianceEngineConstant.PLATFORM_IOS);
        iosReq.setAppIdentifier("com.demo.ios.gap");
        iosReq.setStoreTitle("Demo Beta App");
        iosReq.setStoreDescriptionText("Coming soon! Measure blood pressure with your phone camera.");
        iosReq.setSupportUrl("https://support.example.com/help");
        iosReq.setHasSubscriptionModel(Boolean.TRUE);
        iosReq.setHasIapProductsSubmittedVerified(Boolean.FALSE);
        iosReq.setRequiresPushNotificationToUse(Boolean.TRUE);
        iosReq.setBlocksAppWhenPermissionDenied(Boolean.TRUE);
        iosReq.setDeclaresIpadSupport(Boolean.TRUE);
        iosReq.setHasIpadLayoutVerified(Boolean.FALSE);
        iosReq.setHasIncentivizedReviewOrDeceptiveAds(Boolean.TRUE);
        iosReq.setRawDependencies(Collections.singletonList("GoogleMobileAds:12.0.0"));
        iosReq.setBinaryHygieneFlags(Arrays.asList(
                "IOS_HOT_UPDATE_DYNAMIC_CODE:JSPatch symbol",
                "HARDCODED_IPV4_ADDRESS:http://203.0.113.10/api",
                "IOS_HEALTHKIT_FRAMEWORK:HealthKit.framework"));
        iosReq.setSkipDomainProbe(Boolean.FALSE);

        SdkFingerprintMatcher.MatchResult iosMatch =
                matcher.match(iosReq.getPlatform(), iosReq.getRawDependencies(), snapshot);
        AppAdsTxtProbeVO iosProbe = new AppAdsTxtProbeVO();
        iosProbe.setSupportUrlHttps(true);
        iosProbe.setSupportUrlReachable(false);
        iosProbe.setSupportUrlHttpStatus(404);

        ComplianceRuleEngine.EvaluationResult iosEval =
                ruleEngine.evaluate(iosReq, iosMatch.getDetectedSdks(), iosProbe, snapshot, "zh");
        List<String> iosCodes = iosEval.getFindings().stream().map(ComplianceFindingVO::getRuleCode).toList();
        Assertions.assertTrue(iosCodes.contains("IOS_GUIDELINE_21B_IAP_SUBMISSION"));
        Assertions.assertTrue(iosCodes.contains("IOS_GUIDELINE_252_HOT_UPDATE_CODE"));
        Assertions.assertTrue(iosCodes.contains("IOS_GUIDELINE_15_SUPPORT_URL_PROBE"));
        Assertions.assertTrue(iosCodes.contains("IOS_GUIDELINE_21_IPV6_HARDCODED_IPV4"));
        Assertions.assertTrue(iosCodes.contains("IOS_GUIDELINE_513_HEALTHKIT_AD_CONFLICT"));
        Assertions.assertTrue(iosCodes.contains("IOS_GUIDELINE_454_FORCED_PUSH_OPTIN"));
        Assertions.assertTrue(iosCodes.contains("IOS_GUIDELINE_511_PERMISSION_BLOCKING"));
        Assertions.assertTrue(iosCodes.contains("IOS_GUIDELINE_241_IPAD_COMPATIBILITY"));
        Assertions.assertTrue(iosCodes.contains("STORE_METADATA_BETA_PLACEHOLDER_TERMS"));
        Assertions.assertTrue(iosCodes.contains("STORE_METADATA_MISLEADING_CLAIMS"));
        Assertions.assertTrue(iosCodes.contains("STORE_INCENTIVIZED_REVIEWS_OR_DECEPTIVE_ADS"));

        // Google Play 缺口规则回归
        ScanRequestDTO androidReq = new ScanRequestDTO();
        androidReq.setPlatform(ComplianceEngineConstant.PLATFORM_ANDROID);
        androidReq.setAppIdentifier("com.demo.android.gap");
        androidReq.setHasSubscriptionModel(Boolean.TRUE);
        androidReq.setHasPlayAccountHoldVerified(Boolean.FALSE);
        androidReq.setRawDependencies(Arrays.asList(
                "com.brightdata.:1.0.0",
                "com.android.billingclient_billing:5.2.0"));
        androidReq.setBinaryHygieneFlags(Arrays.asList(
                "ANDROID_HIDDEN_LAUNCHER_ICON:setComponentEnabledSetting",
                "ANDROID_EXTERNAL_APK_UPDATE_LINK:https://dl.example.com/app.apk"));
        androidReq.setSkipDomainProbe(Boolean.TRUE);

        SdkFingerprintMatcher.MatchResult androidMatch =
                matcher.match(androidReq.getPlatform(), androidReq.getRawDependencies(), snapshot);
        ComplianceRuleEngine.EvaluationResult androidEval =
                ruleEngine.evaluate(androidReq, androidMatch.getDetectedSdks(), null, snapshot, "en");
        List<String> androidCodes =
                androidEval.getFindings().stream().map(ComplianceFindingVO::getRuleCode).toList();
        Assertions.assertTrue(androidCodes.contains("ANDROID_PLAY_PROHIBITED_PROXY_SDK"));
        Assertions.assertTrue(androidCodes.contains("ANDROID_PLAY_BILLING_LIBRARY_MIN_VERSION"));
        Assertions.assertTrue(androidCodes.contains("ANDROID_STALKERWARE_HIDDEN_LAUNCHER"));
        Assertions.assertTrue(androidCodes.contains("ANDROID_EXTERNAL_APK_SELF_UPDATE"));
        Assertions.assertTrue(androidCodes.contains("ANDROID_PLAY_SUBSCRIPTION_ACCOUNT_HOLD"));
    }

    private void checkConditionBooleanFlags(RuleDefinitionModel rule, List<String> invalidFields) throws Exception {
        JsonNode cond = rule.getCondition();
        List<String> flagKeys = Arrays.asList(
                "requireFlagFalse", "forbiddenTrueFlag", "whenQuestionnaireTrue",
                "requireQuestionnaireTrue", "unlessFlagTrue");
        for (String key : flagKeys) {
            if (!cond.has(key)) {
                continue;
            }
            String fieldName = cond.path(key).asText();
            if (!isBooleanFlagSupported(fieldName)) {
                invalidFields.add(rule.getRuleCode() + "." + key + "=" + fieldName);
            }
        }
    }

    private boolean isBooleanFlagSupported(String fieldName) throws Exception {
        ScanRequestDTO probeDto = new ScanRequestDTO();
        Field dtoField = findDtoField(fieldName);
        if (dtoField == null) {
            return false;
        }
        dtoField.setAccessible(true);
        dtoField.set(probeDto, Boolean.TRUE);
        Method readFlagMethod = ComplianceRuleEngine.class.getDeclaredMethod(
                "readBooleanFlag", ScanRequestDTO.class, String.class);
        readFlagMethod.setAccessible(true);
        Object result = readFlagMethod.invoke(ruleEngine, probeDto, fieldName);
        return Boolean.TRUE.equals(result);
    }

    private Field findDtoField(String fieldName) {
        try {
            return ScanRequestDTO.class.getDeclaredField(fieldName);
        } catch (NoSuchFieldException ex) {
            return null;
        }
    }

    private void checkBilingualI18n(
            RuleDefinitionModel rule, RuleEngineSnapshot snapshot, List<String> missingI18nRules) {
        Map<String, RuleI18nModel> localeMap = snapshot.getI18nByRuleId().get(rule.getId());
        if (localeMap == null || !localeMap.containsKey("zh") || !localeMap.containsKey("en")) {
            missingI18nRules.add(rule.getRuleCode());
        }
    }

    private Set<String> collectSupportedEvaluators() throws Exception {
        Set<String> evaluators = new HashSet<String>();
        Field[] fields = ComplianceEngineConstant.class.getDeclaredFields();
        for (Field field : fields) {
            if (field.getName().startsWith("EVAL_") && field.getType() == String.class) {
                evaluators.add((String) field.get(null));
            }
        }
        return evaluators;
    }

    private Connection openH2WithComplianceSql() throws Exception {
        String url = "jdbc:h2:mem:compliance_catalog_test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        Connection conn = DriverManager.getConnection(url, "sa", "");
        executePostgresScriptInH2(conn, "sql/compliance.sql");
        executePostgresScriptInH2(conn, "sql/compliance_data.sql");
        return conn;
    }

    private void executePostgresScriptInH2(Connection conn, String resourcePath) throws Exception {
        String rawSql = readClasspathResource(resourcePath);
        String adapted = rawSql
                .replaceAll("(?i)\\bjsonb\\b", "text")
                .replace("::text", "")
                .replaceAll("(?is)create\\s+(?:unique\\s+)?index[^;]+;", "")
                .replaceAll("(?is)comment\\s+on\\s+[^;]+;", "")
                .replaceAll("(?i)\\bbegin\\s*;", "")
                .replaceAll("(?i)\\bcommit\\s*;", "");
        try (Statement stmt = conn.createStatement()) {
            stmt.execute(adapted);
        }
    }

    private String readClasspathResource(String path) throws Exception {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        try (InputStream stream = loader.getResourceAsStream(path)) {
            Assertions.assertNotNull(stream, "测试资源不存在: " + path);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private RuleEngineSnapshot buildSnapshotFromDatabase(Connection conn) throws Exception {
        List<SdkCatalogModel> sdks = loadSdks(conn);
        Map<String, SdkCatalogModel> sdkByCode = new LinkedHashMap<String, SdkCatalogModel>(sdks.size());
        for (SdkCatalogModel sdk : sdks) {
            sdkByCode.put(sdk.getSdkCode(), sdk);
        }
        List<RuleCategoryModel> categories = loadCategories(conn);
        List<RuleDefinitionModel> rules = loadRules(conn);
        Map<Long, Map<String, RuleI18nModel>> i18nMap = loadI18n(conn);
        List<TrademarkCatalogModel> trademarks = loadTrademarks(conn);
        return new RuleEngineSnapshot("sql-test", Instant.now(), sdks, sdkByCode, categories, rules, i18nMap,
                trademarks);
    }

    private List<TrademarkCatalogModel> loadTrademarks(Connection conn) throws Exception {
        String sql = "select id, brand_code, brand_name, brand_category, aliases_json, owner_entity, "
                + "risk_level, match_scope, source_code, source_url, sort "
                + "from compliance_trademark_catalog where data_status = 1 and del_flag = 0 order by sort, id";
        List<TrademarkCatalogModel> list = new ArrayList<TrademarkCatalogModel>();
        try (PreparedStatement ps = conn.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                TrademarkCatalogModel m = new TrademarkCatalogModel();
                m.setId(rs.getLong("id"));
                m.setBrandCode(rs.getString("brand_code"));
                m.setBrandName(rs.getString("brand_name"));
                m.setBrandCategory(rs.getString("brand_category"));
                m.setAliases(parseJson(rs.getString("aliases_json"), LIST_STRING_TYPE, Collections.emptyList()));
                m.setOwnerEntity(rs.getString("owner_entity"));
                m.setRiskLevel(rs.getString("risk_level"));
                m.setMatchScope(rs.getString("match_scope"));
                m.setSourceCode(rs.getString("source_code"));
                m.setSourceUrl(rs.getString("source_url"));
                m.setSort(rs.getInt("sort"));
                list.add(m);
            }
        }
        return list;
    }

    private List<RuleCategoryModel> loadCategories(Connection conn) throws Exception {
        String sql = "select id, category_code, platform_scope, name_zh, name_en, description_zh, description_en, sort "
                + "from compliance_rule_category where data_status = 1 and del_flag = 0 order by sort";
        List<RuleCategoryModel> list = new ArrayList<RuleCategoryModel>();
        try (PreparedStatement ps = conn.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                RuleCategoryModel m = new RuleCategoryModel();
                m.setId(rs.getLong("id"));
                m.setCategoryCode(rs.getString("category_code"));
                m.setPlatformScope(rs.getString("platform_scope"));
                m.setNameZh(rs.getString("name_zh"));
                m.setNameEn(rs.getString("name_en"));
                m.setDescriptionZh(rs.getString("description_zh"));
                m.setDescriptionEn(rs.getString("description_en"));
                m.setSort(rs.getInt("sort"));
                list.add(m);
            }
        }
        return list;
    }

    private List<SdkCatalogModel> loadSdks(Connection conn) throws Exception {
        String sql = "select id, sdk_code, sdk_name, sdk_category, fingerprints_json, min_compliant_version_json, "
                + "app_ads_txt_domain, apple_privacy_manifest_json, google_data_safety_json, skadnetwork_ids_json "
                + "from compliance_sdk_catalog where data_status = 1 and del_flag = 0 order by sort";
        List<SdkCatalogModel> list = new ArrayList<SdkCatalogModel>();
        try (PreparedStatement ps = conn.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                SdkCatalogModel m = new SdkCatalogModel();
                m.setId(rs.getLong("id"));
                m.setSdkCode(rs.getString("sdk_code"));
                m.setSdkName(rs.getString("sdk_name"));
                m.setSdkCategory(rs.getString("sdk_category"));
                m.setFingerprints(parseJson(rs.getString("fingerprints_json"), MAP_STRING_LIST_TYPE, Collections.emptyMap()));
                m.setMinCompliantVersion(parseJson(rs.getString("min_compliant_version_json"), MAP_STRING_TYPE, Collections.emptyMap()));
                m.setAppAdsTxtDomain(rs.getString("app_ads_txt_domain"));
                m.setApplePrivacyManifest(parseTree(rs.getString("apple_privacy_manifest_json")));
                m.setGoogleDataSafety(parseTree(rs.getString("google_data_safety_json")));
                m.setSkadnetworkIds(parseJson(rs.getString("skadnetwork_ids_json"), LIST_STRING_TYPE, Collections.emptyList()));
                list.add(m);
            }
        }
        return list;
    }

    private List<RuleDefinitionModel> loadRules(Connection conn) throws Exception {
        String sql = "select id, rule_code, seo_slug, pillar, platform, severity, guideline_ref, official_doc_url, "
                + "evaluator_type, condition_json, target_markets_json, is_free_preview, sort "
                + "from compliance_rule_definition where data_status = 1 and del_flag = 0 order by sort";
        List<RuleDefinitionModel> list = new ArrayList<RuleDefinitionModel>();
        try (PreparedStatement ps = conn.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                RuleDefinitionModel m = new RuleDefinitionModel();
                m.setId(rs.getLong("id"));
                m.setRuleCode(rs.getString("rule_code"));
                m.setSeoSlug(rs.getString("seo_slug"));
                m.setPillar(rs.getString("pillar"));
                m.setPlatform(rs.getString("platform"));
                m.setSeverity(rs.getString("severity"));
                m.setGuidelineRef(rs.getString("guideline_ref"));
                m.setOfficialDocUrl(rs.getString("official_doc_url"));
                m.setEvaluatorType(rs.getString("evaluator_type"));
                m.setCondition(parseTree(rs.getString("condition_json")));
                m.setTargetMarkets(parseJson(rs.getString("target_markets_json"), LIST_STRING_TYPE,
                        Collections.singletonList(ComplianceEngineConstant.MARKET_GLOBAL)));
                m.setFreePreview(rs.getBoolean("is_free_preview"));
                m.setSort(rs.getInt("sort"));
                list.add(m);
            }
        }
        return list;
    }

    private Map<Long, Map<String, RuleI18nModel>> loadI18n(Connection conn) throws Exception {
        String sql = "select rule_id, locale, title, summary, remediation_steps_md, appeal_hint "
                + "from compliance_rule_i18n where data_status = 1 and del_flag = 0";
        Map<Long, Map<String, RuleI18nModel>> grouped = new HashMap<Long, Map<String, RuleI18nModel>>();
        try (PreparedStatement ps = conn.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                RuleI18nModel m = new RuleI18nModel();
                long ruleId = rs.getLong("rule_id");
                String locale = rs.getString("locale").toLowerCase();
                m.setRuleId(ruleId);
                m.setLocale(locale);
                m.setTitle(rs.getString("title"));
                m.setSummary(rs.getString("summary"));
                m.setRemediationStepsMd(rs.getString("remediation_steps_md"));
                m.setAppealHint(rs.getString("appeal_hint"));
                Map<String, RuleI18nModel> localeMap = grouped.get(ruleId);
                if (localeMap == null) {
                    localeMap = new HashMap<String, RuleI18nModel>();
                    grouped.put(ruleId, localeMap);
                }
                localeMap.put(locale, m);
            }
        }
        return grouped;
    }

    private <T> T parseJson(String raw, TypeReference<T> typeRef, T defaultValue) throws Exception {
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        return objectMapper.readValue(raw, typeRef);
    }

    private JsonNode parseTree(String raw) throws Exception {
        if (raw == null || raw.isBlank()) {
            return objectMapper.createObjectNode();
        }
        return objectMapper.readTree(raw);
    }
}
