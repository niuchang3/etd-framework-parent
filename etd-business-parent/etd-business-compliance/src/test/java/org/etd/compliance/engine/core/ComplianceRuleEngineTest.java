package org.etd.compliance.engine.core;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.controller.dto.ScanRequestDTO;
import org.etd.compliance.engine.controller.vo.ArtifactsBundleVO;
import org.etd.compliance.engine.controller.vo.ComplianceFindingVO;
import org.etd.compliance.engine.model.RuleDefinitionModel;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.model.RuleI18nModel;
import org.etd.compliance.engine.model.SdkCatalogModel;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/** 聚焦验证合规发动机核心链路：指纹识别、按区域过滤规则评估、双语渲染与交付物合成。 */
class ComplianceRuleEngineTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final SdkFingerprintMatcher matcher = new SdkFingerprintMatcher();
    private final ComplianceRuleEngine ruleEngine = new ComplianceRuleEngine();
    private final ArtifactGenerator artifactGenerator = new ArtifactGenerator();

    @Test
    void shouldDetectPaymentAndAuthBlockersAndGenerateArtifacts() throws Exception {
        RuleEngineSnapshot snapshot = buildTestSnapshot();
        ScanRequestDTO request = new ScanRequestDTO();
        request.setPlatform("ios");
        request.setAppIdentifier("com.demo.payapp");
        request.setTargetMarkets(Collections.singletonList("US"));
        request.setBusinessGoodsType(ComplianceEngineConstant.GOODS_DIGITAL);
        request.setHasPrivacyManifest(Boolean.FALSE);
        request.setRawDependencies(Arrays.asList("StripePaymentSheet:23.26.0", "FBSDKLoginKit:17.1.0", "UnknownLib"));

        SdkFingerprintMatcher.MatchResult match = matcher.match("ios", request.getRawDependencies(), snapshot);
        Assertions.assertEquals(2, match.getDetectedSdks().size());
        Assertions.assertEquals(1, match.getUnknownDependencies().size());
        Assertions.assertEquals("UnknownLib", match.getUnknownDependencies().get(0));

        ComplianceRuleEngine.EvaluationResult eval =
                ruleEngine.evaluate(request, match.getDetectedSdks(), null, snapshot, "zh");
        Assertions.assertEquals(2, eval.getFindings().size());
        List<String> hitCodes = eval.getFindings().stream().map(ComplianceFindingVO::getRuleCode).toList();
        Assertions.assertTrue(hitCodes.contains("PAY_APPLE_311_CONFLICT"));
        Assertions.assertTrue(hitCodes.contains("AUTH_APPLE_48_SIWA_REQUIRED"));
        Assertions.assertFalse(hitCodes.contains("PRIVACY_EEA_DSA_TRADER_REQUIRED"));

        ArtifactsBundleVO artifacts = artifactGenerator.generate(request, match.getDetectedSdks(), snapshot);
        Assertions.assertTrue(artifacts.getApplePrivacyManifestXml().contains("NSPrivacyCollectedDataTypePaymentInfo"));
        Assertions.assertTrue(artifacts.getGoogleDataSafetyCsv()
                .contains("Question ID,Response ID,Answer requirement,Question label,Response value"));
        Assertions.assertTrue(artifacts.getGoogleDataSafetyCsv()
                .contains("PSL_DATA_TYPE_COLLECTED,USER_PAYMENT_INFO,MULTIPLE_CHOICE,Collected data type: USER_PAYMENT_INFO,TRUE"));
    }

    @Test
    void shouldTriggerEeaRuleOnlyWhenEeaTargetMarketSelected() throws Exception {
        RuleEngineSnapshot snapshot = buildTestSnapshot();
        ScanRequestDTO request = new ScanRequestDTO();
        request.setPlatform("ios");
        request.setAppIdentifier("com.demo.euapp");
        request.setTargetMarkets(Collections.singletonList("EEA"));
        request.setHasMonetization(Boolean.TRUE);
        request.setHasDsaTraderVerified(Boolean.FALSE);

        ComplianceRuleEngine.EvaluationResult eval =
                ruleEngine.evaluate(request, Collections.emptyList(), null, snapshot, "en");
        List<String> hitCodes = eval.getFindings().stream().map(ComplianceFindingVO::getRuleCode).toList();
        Assertions.assertTrue(hitCodes.contains("PRIVACY_EEA_DSA_TRADER_REQUIRED"));
    }

    @Test
    void shouldIgnorePlatformNoiseInUnknownDependencies() throws Exception {
        RuleEngineSnapshot snapshot = buildTestSnapshot();
        List<String> rawDeps = Arrays.asList(
                "androidx.core_core:1.13.1",
                "kotlinx_coroutines_core:1.8.1",
                "com.google.dagger_dagger:2.58",
                "androidx.arch.core_core-runtime:task ':arch:core:core-runtime:writeVersionFile' property 'version'",
                "com.mbridge.msdk.video:16.7.0"
        );
        SdkFingerprintMatcher.MatchResult match = matcher.match("android", rawDeps, snapshot);
        Assertions.assertEquals(1, match.getUnknownDependencies().size());
        Assertions.assertEquals("com.mbridge.msdk.video", match.getUnknownDependencies().get(0));
    }

    @Test
    void shouldEvaluateNewIosSdkRequiredReasonApiAndPrivacyPolicyRules() throws Exception {
        RuleEngineSnapshot base = buildTestSnapshot();
        RuleDefinitionModel minIosSdkRule = new RuleDefinitionModel();
        minIosSdkRule.setId(201L);
        minIosSdkRule.setRuleCode("STORE_IOS_MIN_SDK_VERSION");
        minIosSdkRule.setPillar(ComplianceEngineConstant.PILLAR_STORE_READINESS);
        minIosSdkRule.setPlatform("ios");
        minIosSdkRule.setSeverity(ComplianceEngineConstant.SEVERITY_BLOCKER);
        minIosSdkRule.setEvaluatorType(ComplianceEngineConstant.EVAL_MIN_IOS_SDK);
        minIosSdkRule.setCondition(objectMapper.readTree("{\"minIosSdk\":\"26.0\"}"));
        minIosSdkRule.setTargetMarkets(Collections.singletonList("GLOBAL"));

        RuleDefinitionModel privacyUrlRule = new RuleDefinitionModel();
        privacyUrlRule.setId(202L);
        privacyUrlRule.setRuleCode("PRIVACY_POLICY_URL_UNREACHABLE");
        privacyUrlRule.setPillar(ComplianceEngineConstant.PILLAR_PRIVACY_LAW);
        privacyUrlRule.setPlatform("both");
        privacyUrlRule.setSeverity(ComplianceEngineConstant.SEVERITY_BLOCKER);
        privacyUrlRule.setEvaluatorType(ComplianceEngineConstant.EVAL_PRIVACY_POLICY_PROBE);
        privacyUrlRule.setCondition(objectMapper.readTree("{\"requireHttps\":true}"));
        privacyUrlRule.setTargetMarkets(Collections.singletonList("GLOBAL"));

        RuleDefinitionModel ugcRule = new RuleDefinitionModel();
        ugcRule.setId(203L);
        ugcRule.setRuleCode("CONTENT_UGC_AI_MODERATION_REQUIRED");
        ugcRule.setPillar(ComplianceEngineConstant.PILLAR_STORE_READINESS);
        ugcRule.setPlatform("both");
        ugcRule.setSeverity(ComplianceEngineConstant.SEVERITY_BLOCKER);
        ugcRule.setEvaluatorType(ComplianceEngineConstant.EVAL_BOOLEAN_CONFIG_CONFLICT);
        ugcRule.setCondition(objectMapper.readTree(
                "{\"whenQuestionnaireTrue\":\"hasUgcOrAiContent\",\"requireQuestionnaireTrue\":\"hasContentModerationFlow\"}"));
        ugcRule.setTargetMarkets(Collections.singletonList("GLOBAL"));

        RuleEngineSnapshot snapshot = new RuleEngineSnapshot(
                "2026.12.1",
                Instant.now(),
                base.getSdks(),
                base.getSdkByCode(),
                Arrays.asList(minIosSdkRule, privacyUrlRule, ugcRule),
                Collections.emptyMap());

        ScanRequestDTO request = new ScanRequestDTO();
        request.setPlatform("ios");
        request.setAppIdentifier("com.demo.ugcapp");
        request.setIosBuildSdkVersion("18.5");
        request.setPrivacyPolicyUrl("http://example.com/privacy");
        request.setHasUgcOrAiContent(Boolean.TRUE);
        request.setHasContentModerationFlow(Boolean.FALSE);

        ComplianceRuleEngine.EvaluationResult eval =
                ruleEngine.evaluate(request, Collections.emptyList(), null, snapshot, "zh");
        List<String> hitCodes = eval.getFindings().stream().map(ComplianceFindingVO::getRuleCode).toList();
        Assertions.assertTrue(hitCodes.contains("STORE_IOS_MIN_SDK_VERSION"));
        Assertions.assertTrue(hitCodes.contains("PRIVACY_POLICY_URL_UNREACHABLE"));
        Assertions.assertTrue(hitCodes.contains("CONTENT_UGC_AI_MODERATION_REQUIRED"));
    }

    @Test
    void shouldMergePrivacyManifestDataTypesAndSeparateEeaConsentAndSkip16KbWarningInBinaryMode() throws Exception {
        SdkCatalogModel firebase = new SdkCatalogModel();
        firebase.setId(11L);
        firebase.setSdkCode("firebase_analytics");
        firebase.setSdkName("Firebase Analytics");
        firebase.setSdkCategory("ANALYTICS");
        firebase.setFingerprints(Collections.singletonMap("iosFrameworks", Collections.singletonList("FirebaseAnalytics")));
        firebase.setApplePrivacyManifest(objectMapper.readTree(
                "{\"collectedDataTypes\":[{\"type\":\"NSPrivacyCollectedDataTypeDeviceID\",\"linked\":false,\"tracking\":false,\"purposes\":[\"NSPrivacyCollectedDataTypePurposeAnalytics\"]}],\"requiredReasonApis\":[]}"));

        SdkCatalogModel admob = new SdkCatalogModel();
        admob.setId(12L);
        admob.setSdkCode("google_admob");
        admob.setSdkName("Google AdMob");
        admob.setSdkCategory(ComplianceEngineConstant.CATEGORY_AD_NETWORK);
        admob.setFingerprints(Collections.singletonMap("iosFrameworks", Collections.singletonList("GoogleMobileAds")));
        admob.setApplePrivacyManifest(objectMapper.readTree(
                "{\"collectedDataTypes\":[{\"type\":\"NSPrivacyCollectedDataTypeDeviceID\",\"linked\":false,\"tracking\":true,\"purposes\":[\"NSPrivacyCollectedDataTypePurposeThirdPartyAdvertising\"]}],\"requiredReasonApis\":[]}"));

        RuleDefinitionModel consentRule = new RuleDefinitionModel();
        consentRule.setId(301L);
        consentRule.setRuleCode("AD_EEA_CONSENT_MODE_V2_MISSING");
        consentRule.setPillar(ComplianceEngineConstant.PILLAR_AD_SAFETY);
        consentRule.setPlatform("both");
        consentRule.setSeverity(ComplianceEngineConstant.SEVERITY_BLOCKER);
        consentRule.setEvaluatorType(ComplianceEngineConstant.EVAL_MISSING_MANIFEST_KEY);
        consentRule.setCondition(objectMapper.readTree(
                "{\"requireCmpForSdks\":[\"google_admob\"],\"requireConsentModeV2ForSdks\":[\"firebase_analytics\"],\"requireAnySdkCategory\":\"CMP\"}"));
        consentRule.setTargetMarkets(Collections.singletonList("EEA"));

        RuleDefinitionModel warn16KbRule = new RuleDefinitionModel();
        warn16KbRule.setId(302L);
        warn16KbRule.setRuleCode("ANDROID_16KB_PAGE_SIZE_CHECK");
        warn16KbRule.setPillar(ComplianceEngineConstant.PILLAR_STORE_READINESS);
        warn16KbRule.setPlatform("android");
        warn16KbRule.setSeverity(ComplianceEngineConstant.SEVERITY_WARNING);
        warn16KbRule.setEvaluatorType(ComplianceEngineConstant.EVAL_NATIVE_LIB_CHECK);
        warn16KbRule.setCondition(objectMapper.readTree(
                "{\"warn16KbAlignmentWhenNativeLibsPresent\":true,\"skipWhenBinaryMode\":true}"));
        warn16KbRule.setTargetMarkets(Collections.singletonList("GLOBAL"));

        Map<String, SdkCatalogModel> byCode = new HashMap<String, SdkCatalogModel>();
        byCode.put(firebase.getSdkCode(), firebase);
        byCode.put(admob.getSdkCode(), admob);
        RuleEngineSnapshot snapshot = new RuleEngineSnapshot(
                "2026.12.2",
                Instant.now(),
                Arrays.asList(firebase, admob),
                byCode,
                Arrays.asList(consentRule, warn16KbRule),
                Collections.emptyMap());

        // 1. 仅接 Firebase Analytics + 已配 Consent Mode v2 键（无 CMP）：不应误报
        ScanRequestDTO firebaseOnlyReq = new ScanRequestDTO();
        firebaseOnlyReq.setPlatform("android");
        firebaseOnlyReq.setInputMode("binary");
        firebaseOnlyReq.setAppIdentifier("com.demo.analytics");
        firebaseOnlyReq.setTargetMarkets(Collections.singletonList("EEA"));
        firebaseOnlyReq.setHasConsentModeV2Keys(Boolean.TRUE);
        firebaseOnlyReq.setHasNativeSoLibs(Boolean.TRUE);
        firebaseOnlyReq.setRawDependencies(Collections.singletonList("firebase_analytics"));
        SdkFingerprintMatcher.MatchResult fbMatch =
                matcher.match("android", firebaseOnlyReq.getRawDependencies(), snapshot);
        ComplianceRuleEngine.EvaluationResult fbEval =
                ruleEngine.evaluate(firebaseOnlyReq, fbMatch.getDetectedSdks(), null, snapshot, "zh");
        Assertions.assertTrue(fbEval.getFindings().isEmpty());

        // 2. 合并 Firebase + AdMob 的 PrivacyInfo.xcprivacy：DeviceID 应保留 tracking=true 与双用途并集
        ScanRequestDTO bothReq = new ScanRequestDTO();
        bothReq.setPlatform("ios");
        bothReq.setAppIdentifier("com.demo.ads");
        bothReq.setRawDependencies(Arrays.asList("FirebaseAnalytics", "GoogleMobileAds"));
        SdkFingerprintMatcher.MatchResult bothMatch =
                matcher.match("ios", bothReq.getRawDependencies(), snapshot);
        ArtifactsBundleVO artifacts = artifactGenerator.generate(bothReq, bothMatch.getDetectedSdks(), snapshot);
        String manifestXml = artifacts.getApplePrivacyManifestXml();
        Assertions.assertTrue(manifestXml.contains("<key>NSPrivacyCollectedDataTypeTracking</key>\n      <true/>"));
        Assertions.assertTrue(manifestXml.contains("NSPrivacyCollectedDataTypePurposeAnalytics"));
        Assertions.assertTrue(manifestXml.contains("NSPrivacyCollectedDataTypePurposeThirdPartyAdvertising"));
    }

    private RuleEngineSnapshot buildTestSnapshot() throws Exception {
        SdkCatalogModel stripe = new SdkCatalogModel();
        stripe.setId(1L);
        stripe.setSdkCode("stripe_sdk");
        stripe.setSdkName("Stripe Mobile SDK");
        stripe.setSdkCategory(ComplianceEngineConstant.CATEGORY_THIRD_PARTY_PAYMENT);
        stripe.setFingerprints(Collections.singletonMap("iosFrameworks", Collections.singletonList("StripePaymentSheet")));
        stripe.setMinCompliantVersion(Collections.singletonMap("ios", "23.25.0"));
        stripe.setApplePrivacyManifest(objectMapper.readTree(
                "{\"collectedDataTypes\":[{\"type\":\"NSPrivacyCollectedDataTypePaymentInfo\",\"linked\":true,\"tracking\":false,\"purposes\":[\"NSPrivacyCollectedDataTypePurposeAppFunctionality\"]}],\"requiredReasonApis\":[]}"));
        stripe.setGoogleDataSafety(objectMapper.readTree(
                "{\"collected\":[\"USER_PAYMENT_INFO\"],\"shared\":[],\"purposes\":[\"APP_FUNCTIONALITY\"]}"));

        SdkCatalogModel fbLogin = new SdkCatalogModel();
        fbLogin.setId(2L);
        fbLogin.setSdkCode("facebook_login");
        fbLogin.setSdkName("Facebook Login");
        fbLogin.setSdkCategory(ComplianceEngineConstant.CATEGORY_SOCIAL_LOGIN);
        fbLogin.setFingerprints(Collections.singletonMap("iosFrameworks", Collections.singletonList("FBSDKLoginKit")));
        fbLogin.setMinCompliantVersion(Collections.singletonMap("ios", "17.0.0"));

        RuleDefinitionModel payRule = new RuleDefinitionModel();
        payRule.setId(101L);
        payRule.setRuleCode("PAY_APPLE_311_CONFLICT");
        payRule.setPillar(ComplianceEngineConstant.PILLAR_PAYMENT);
        payRule.setPlatform("ios");
        payRule.setSeverity(ComplianceEngineConstant.SEVERITY_BLOCKER);
        payRule.setEvaluatorType(ComplianceEngineConstant.EVAL_SDK_CONFLICT);
        payRule.setCondition(objectMapper.readTree(
                "{\"hasSdkCategory\":\"THIRD_PARTY_PAYMENT\",\"businessGoodsType\":\"DIGITAL_GOODS\"}"));
        payRule.setTargetMarkets(Collections.singletonList("GLOBAL"));

        RuleDefinitionModel siwaRule = new RuleDefinitionModel();
        siwaRule.setId(102L);
        siwaRule.setRuleCode("AUTH_APPLE_48_SIWA_REQUIRED");
        siwaRule.setPillar(ComplianceEngineConstant.PILLAR_STORE_READINESS);
        siwaRule.setPlatform("ios");
        siwaRule.setSeverity(ComplianceEngineConstant.SEVERITY_BLOCKER);
        siwaRule.setEvaluatorType(ComplianceEngineConstant.EVAL_MISSING_ENTITLEMENT);
        siwaRule.setCondition(objectMapper.readTree(
                "{\"hasSdkCategory\":\"SOCIAL_LOGIN\",\"requiredEntitlement\":\"com.apple.developer.applesignin\"}"));
        siwaRule.setTargetMarkets(Collections.singletonList("GLOBAL"));

        RuleDefinitionModel eeaDsaRule = new RuleDefinitionModel();
        eeaDsaRule.setId(103L);
        eeaDsaRule.setRuleCode("PRIVACY_EEA_DSA_TRADER_REQUIRED");
        eeaDsaRule.setPillar(ComplianceEngineConstant.PILLAR_PRIVACY_LAW);
        eeaDsaRule.setPlatform("both");
        eeaDsaRule.setSeverity(ComplianceEngineConstant.SEVERITY_WARNING);
        eeaDsaRule.setEvaluatorType(ComplianceEngineConstant.EVAL_BOOLEAN_CONFIG_CONFLICT);
        eeaDsaRule.setCondition(objectMapper.readTree(
                "{\"whenQuestionnaireTrue\":\"hasMonetization\",\"requireQuestionnaireTrue\":\"hasDsaTraderVerified\"}"));
        eeaDsaRule.setTargetMarkets(Collections.singletonList("EEA"));

        Map<Long, Map<String, RuleI18nModel>> i18n = new HashMap<Long, Map<String, RuleI18nModel>>();
        RuleI18nModel payZh = new RuleI18nModel();
        payZh.setRuleId(101L);
        payZh.setLocale("zh");
        payZh.setTitle("iOS 数字商品检测到第三方支付 {{detectedSdks}}");
        payZh.setSummary("触发 3.1.1");
        i18n.put(101L, Collections.singletonMap("zh", payZh));

        Map<String, SdkCatalogModel> byCode = new HashMap<String, SdkCatalogModel>();
        byCode.put(stripe.getSdkCode(), stripe);
        byCode.put(fbLogin.getSdkCode(), fbLogin);

        return new RuleEngineSnapshot(
                "2026.11.1",
                Instant.now(),
                Arrays.asList(stripe, fbLogin),
                byCode,
                Arrays.asList(payRule, siwaRule, eeaDsaRule),
                i18n);
    }
}
