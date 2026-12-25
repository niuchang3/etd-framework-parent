package org.etd.compliance.engine.core;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.etd.compliance.engine.constant.CheckStatus;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.constant.EvidenceCode;
import org.etd.compliance.engine.controller.vo.ArtifactsBundleVO;
import org.etd.compliance.engine.controller.vo.ComplianceFindingVO;
import org.etd.compliance.engine.controller.vo.DetectedSdkVO;
import org.etd.compliance.engine.evaluator.RuleContext;
import org.etd.compliance.engine.evaluator.RuleEvaluator;
import org.etd.compliance.engine.evaluator.VersionEvaluator;
import org.etd.compliance.engine.model.PolicyLibrary;
import org.etd.compliance.engine.model.RuleCategoryModel;
import org.etd.compliance.engine.model.RuleDefinitionModel;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.model.RuleI18nModel;
import org.etd.compliance.engine.model.ScanFacts;
import org.etd.compliance.engine.model.SdkCatalogModel;
import org.etd.compliance.engine.model.SdkKnowledge.Fingerprint;
import org.etd.compliance.engine.model.SdkKnowledge.Policy;
import org.etd.compliance.engine.model.SdkKnowledge.Practice;
import org.etd.compliance.engine.model.SdkKnowledge.Source;
import org.etd.compliance.engine.model.SdkKnowledge.VersionRule;
import org.etd.compliance.engine.model.TrademarkCatalogModel;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

/** 聚焦验证合规发动机核心链路：指纹识别、按区域过滤规则评估、双语渲染与交付物合成。 */
class ComplianceRuleEngineTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final SdkFingerprintMatcher matcher = new SdkFingerprintMatcher();
    private final RuleEvaluatorRegistry registry = new RuleEvaluatorRegistry();
    private final ComplianceRuleEngine ruleEngine = new ComplianceRuleEngine(registry);
    private final ArtifactGenerator artifactGenerator = new ArtifactGenerator();

    @Test
    void shouldRejectDuplicateEvaluatorTypesBeforeScanning() {
        RuleEvaluator[] versions = VersionEvaluator.values();
        Assertions.assertThrows(IllegalStateException.class, () -> new RuleEvaluatorRegistry(versions, versions));
    }

    /** 空返回和抛错只能影响当前项，后续规则必须正常产出，保留证据用于定位。 */
    @Test
    void shouldIsolateNullAndThrowingEvaluators() {
        RuleEvaluator broken = Mockito.mock(RuleEvaluator.class);
        Mockito.when(broken.getType()).thenReturn(ComplianceEngineConstant.EVAL_BOOLEAN_CONFIG_CONFLICT);
        Mockito.when(broken.evaluate(Mockito.any(RuleContext.class))).thenReturn(null).thenThrow(IllegalArgumentException.class);
        RuleEvaluator[] implementations = {broken, VersionEvaluator.MIN_TARGET_SDK};
        RuleEvaluatorRegistry isolated = new RuleEvaluatorRegistry(implementations);
        ComplianceRuleEngine engine = new ComplianceRuleEngine(isolated);
        ScanFacts facts = new ScanFacts();
        facts.setPlatform(ComplianceEngineConstant.PLATFORM_ANDROID);
        facts.setDebuggable(false);
        facts.setTargetSdkVersion(36);
        List<DetectedSdkVO> sdks = List.of();
        RuleEngineSnapshot snapshot = createIsolationSnapshot();
        ComplianceRuleEngine.EvaluationResult result = engine.evaluate(facts, sdks, null, snapshot, "zh");
        Assertions.assertEquals(2, result.getStatusCounts().get(CheckStatus.ERROR));
        Assertions.assertEquals(1, result.getStatusCounts().get(CheckStatus.PASSED));
        Assertions.assertEquals(CheckStatus.PASSED, result.getChecks().getLast().getStatus());
        Set<EvidenceCode> expected = Set.of(EvidenceCode.DEBUGGABLE);
        Assertions.assertEquals(expected, result.getChecks().getFirst().getEvidenceCodes());
        Assertions.assertTrue(result.getFindings().isEmpty());
    }

    private RuleEngineSnapshot createIsolationSnapshot() {
        List<RuleDefinitionModel> rules = new ArrayList<>();
        for (String code : List.of("NULL_RESULT", "EXCEPTION", "VALID")) {
            RuleDefinitionModel rule = new RuleDefinitionModel();
            rule.setRuleCode(code);
            rule.setPlatform(ComplianceEngineConstant.PLATFORM_ANDROID);
            ObjectNode condition = objectMapper.createObjectNode();
            if ("VALID".equals(code)) {
                rule.setEvaluatorType(ComplianceEngineConstant.EVAL_MIN_TARGET_SDK);
                condition.put("minTargetSdk", 36);
            } else {
                rule.setEvaluatorType(ComplianceEngineConstant.EVAL_BOOLEAN_CONFIG_CONFLICT);
                condition.put("forbiddenTrueFlag", "debuggable");
            }
            rule.setCondition(condition);
            rules.add(rule);
        }
        List<SdkCatalogModel> sdks = List.of();
        Map<String, SdkCatalogModel> sdkByCode = Map.of();
        Map<Long, Map<String, RuleI18nModel>> texts = Map.of();
        return testSnapshot("sample", Instant.EPOCH, sdks, sdkByCode, rules, texts);
    }

    @Test
    void shouldDetectPaymentAndAuthBlockersAndGenerateArtifacts() throws Exception {
        RuleEngineSnapshot snapshot = buildTestSnapshot();
        ScanFacts request = new ScanFacts();
        request.setPlatform("ios");
        request.setAppIdentifier("com.demo.payapp");
        request.setUsesThirdPartyPrimaryLogin(true);
        request.setHasAppleLoginException(false);
        request.setHasEquivalentLogin(false);
        request.setTargetMarkets(Collections.singletonList("US"));
        request.setBusinessGoodsType(ComplianceEngineConstant.GOODS_DIGITAL);
        request.setHasPrivacyManifest(Boolean.FALSE);
        request.setEntitlements(Collections.emptyList());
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
        ScanFacts request = new ScanFacts();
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

        RuleEngineSnapshot snapshot = testSnapshot(
                "2026.12.1",
                Instant.now(),
                base.getSdks(),
                base.getSdkByCode(),
                Arrays.asList(minIosSdkRule, privacyUrlRule, ugcRule),
                Collections.emptyMap());

        ScanFacts request = new ScanFacts();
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
        configureSdk(firebase, "iosFrameworks", "FirebaseAnalytics");
        setPractice(firebase, "DeviceID", "Analytics", false, false);

        SdkCatalogModel admob = new SdkCatalogModel();
        admob.setId(12L);
        admob.setSdkCode("google_admob");
        admob.setSdkName("Google AdMob");
        admob.setSdkCategory(ComplianceEngineConstant.CATEGORY_AD_NETWORK);
        configureSdk(admob, "iosFrameworks", "GoogleMobileAds");
        setPractice(admob, "DeviceID", "ThirdPartyAdvertising", true, false);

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
        RuleEngineSnapshot snapshot = testSnapshot(
                "2026.12.2",
                Instant.now(),
                Arrays.asList(firebase, admob),
                byCode,
                Arrays.asList(consentRule, warn16KbRule),
                Collections.emptyMap());

        // 1. 仅接 Firebase Analytics + 已配 Consent Mode v2 键（无 CMP）：不应误报
        ScanFacts firebaseOnlyReq = new ScanFacts();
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
        ScanFacts bothReq = new ScanFacts();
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

    @Test
    void shouldSupportMultiSdkMatchUnknownStatusAndSafeArtifacts() throws Exception {
        SdkCatalogModel admob = new SdkCatalogModel();
        admob.setId(31L);
        admob.setSdkCode("google_admob");
        admob.setSdkName("Google AdMob");
        admob.setSdkCategory(ComplianceEngineConstant.CATEGORY_AD_NETWORK);
        configureSdk(admob, "flutterPubPackages", "google_mobile_ads");
        List<String> reasons = List.of();
        Policy domain = new Policy("both", "APP_ADS_TXT", "google.com", reasons, "test", "DOC");
        List<Policy> policies = List.of(domain);
        admob.setPolicies(policies);

        SdkCatalogModel ump = new SdkCatalogModel();
        ump.setId(32L);
        ump.setSdkCode("google_ump");
        ump.setSdkName("Google UMP");
        ump.setSdkCategory(ComplianceEngineConstant.CATEGORY_CMP);
        configureSdk(ump, "flutterPubPackages", "google_mobile_ads");

        RuleDefinitionModel privacyUrlRule = new RuleDefinitionModel();
        privacyUrlRule.setId(401L);
        privacyUrlRule.setRuleCode("PRIVACY_POLICY_URL_UNREACHABLE");
        privacyUrlRule.setPillar(ComplianceEngineConstant.PILLAR_PRIVACY_LAW);
        privacyUrlRule.setPlatform("android");
        privacyUrlRule.setSeverity(ComplianceEngineConstant.SEVERITY_BLOCKER);
        privacyUrlRule.setEvaluatorType(ComplianceEngineConstant.EVAL_PRIVACY_POLICY_PROBE);
        privacyUrlRule.setCondition(objectMapper.readTree("{\"requireHttps\":true}"));
        privacyUrlRule.setTargetMarkets(Collections.singletonList("GLOBAL"));

        Map<String, SdkCatalogModel> byCode = new HashMap<String, SdkCatalogModel>();
        byCode.put(admob.getSdkCode(), admob);
        byCode.put(ump.getSdkCode(), ump);
        RuleEngineSnapshot snapshot = testSnapshot(
                "2026.12.5",
                Instant.now(),
                Arrays.asList(admob, ump),
                byCode,
                Collections.singletonList(privacyUrlRule),
                Collections.emptyMap());

        // 共享桥接库只提供候选，不证明原生模块都已集成。
        SdkFingerprintMatcher.MatchResult match =
                matcher.match("android", Collections.singletonList("google_mobile_ads:5.1.0"), snapshot);
        Assertions.assertTrue(match.getDetectedSdks().isEmpty());
        List<String> expected = List.of("google_admob", "google_ump");
        Assertions.assertEquals(expected, match.getAmbiguousDependencies().get("google_mobile_ads:5.1.0"));

        // 2. 未填 privacyPolicyUrl 时应归入 UNKNOWN 而非 PASSED
        ScanFacts req = new ScanFacts();
        req.setPlatform("android");
        req.setAppIdentifier("com.demo.flutter");
        req.setUsesCleartextTraffic(Boolean.TRUE);
        ComplianceRuleEngine.EvaluationResult eval =
                ruleEngine.evaluate(req, match.getDetectedSdks(), null, snapshot, "zh");
        Assertions.assertTrue(eval.getFindings().isEmpty());
        Assertions.assertEquals(0, eval.getStatusCounts().get(CheckStatus.PASSED));
        Assertions.assertEquals(1, eval.getStatusCounts().get(CheckStatus.UNKNOWN));

        // 3. PrivacyInfo 绝不能把 google.com 写入 NSPrivacyTrackingDomains；明文流量时 Data Safety 传输加密应为 FALSE
        ArtifactsBundleVO artifacts = artifactGenerator.generate(req, match.getDetectedSdks(), snapshot);
        Assertions.assertFalse(artifacts.getApplePrivacyManifestXml().contains("<string>google.com</string>"));
        Assertions.assertTrue(artifacts.getGoogleDataSafetyCsv().contains("PSL_DATA_COLLECTION_ENCRYPTED_IN_TRANSIT,,REQUIRED,Is all of the user data collected by your app encrypted in transit?,FALSE"));
    }

    @Test
    void shouldHonorRequireFlagFalseFgsMissingFlagEeaAdCategoryEntitlementListAndTargetMarketIsolation() throws Exception {
        SdkCatalogModel openai = new SdkCatalogModel();
        openai.setId(51L);
        openai.setSdkCode("openai_sdk");
        openai.setSdkName("OpenAI SDK");
        openai.setSdkCategory("AI_PROVIDER");
        configureSdk(openai, "iosPodsOrSpm", "OpenAI");

        SdkCatalogModel applovin = new SdkCatalogModel();
        applovin.setId(52L);
        applovin.setSdkCode("applovin_max");
        applovin.setSdkName("AppLovin MAX");
        applovin.setSdkCategory(ComplianceEngineConstant.CATEGORY_AD_NETWORK);
        configureSdk(applovin, "iosFrameworks", "AppLovinSDK");

        SdkCatalogModel stripe = new SdkCatalogModel();
        stripe.setId(53L);
        stripe.setSdkCode("stripe_sdk");
        stripe.setSdkName("Stripe");
        stripe.setSdkCategory(ComplianceEngineConstant.CATEGORY_THIRD_PARTY_PAYMENT);
        configureSdk(stripe, "iosFrameworks", "Stripe");

        RuleDefinitionModel aiRule = new RuleDefinitionModel();
        aiRule.setId(501L);
        aiRule.setRuleCode("APPLE_512I_AI_DATA_SHARING_DISCLOSURE");
        aiRule.setPillar(ComplianceEngineConstant.PILLAR_PRIVACY_LAW);
        aiRule.setPlatform("ios");
        aiRule.setSeverity(ComplianceEngineConstant.SEVERITY_BLOCKER);
        aiRule.setEvaluatorType(ComplianceEngineConstant.EVAL_SDK_CONFLICT);
        aiRule.setCondition(objectMapper.readTree(
                "{\"hasSdkCategory\":\"AI_PROVIDER\",\"requireFlagFalse\":\"hasAiDataSharingDisclosure\"}"));
        aiRule.setTargetMarkets(Collections.singletonList("GLOBAL"));

        RuleDefinitionModel payRule = new RuleDefinitionModel();
        payRule.setId(502L);
        payRule.setRuleCode("PAY_APPLE_311_CONFLICT");
        payRule.setPillar(ComplianceEngineConstant.PILLAR_PAYMENT);
        payRule.setPlatform("ios");
        payRule.setSeverity(ComplianceEngineConstant.SEVERITY_BLOCKER);
        payRule.setEvaluatorType(ComplianceEngineConstant.EVAL_SDK_CONFLICT);
        payRule.setCondition(objectMapper.readTree(
                "{\"hasSdkCategory\":\"THIRD_PARTY_PAYMENT\",\"businessGoodsType\":\"DIGITAL_GOODS\",\"unlessHasEntitlements\":[\"com.apple.developer.storekit.external-purchase\",\"com.apple.developer.storekit.external-purchase-link\"]}"));
        payRule.setTargetMarkets(Collections.singletonList("GLOBAL"));

        RuleDefinitionModel eeaCmpRule = new RuleDefinitionModel();
        eeaCmpRule.setId(503L);
        eeaCmpRule.setRuleCode("AD_EEA_CONSENT_MODE_V2_MISSING");
        eeaCmpRule.setPillar(ComplianceEngineConstant.PILLAR_AD_SAFETY);
        eeaCmpRule.setPlatform("both");
        eeaCmpRule.setSeverity(ComplianceEngineConstant.SEVERITY_BLOCKER);
        eeaCmpRule.setEvaluatorType(ComplianceEngineConstant.EVAL_MISSING_MANIFEST_KEY);
        eeaCmpRule.setCondition(objectMapper.readTree(
                "{\"requireCmpForCategories\":[\"AD_NETWORK\"],\"requireAnySdkCategory\":\"CMP\"}"));
        eeaCmpRule.setTargetMarkets(Collections.singletonList("EEA"));

        RuleDefinitionModel fgsRule = new RuleDefinitionModel();
        fgsRule.setId(504L);
        fgsRule.setRuleCode("ANDROID_FGS_TYPE_MISMATCH");
        fgsRule.setPillar(ComplianceEngineConstant.PILLAR_STORE_READINESS);
        fgsRule.setPlatform("android");
        fgsRule.setSeverity(ComplianceEngineConstant.SEVERITY_BLOCKER);
        fgsRule.setEvaluatorType(ComplianceEngineConstant.EVAL_ANDROID_FGS_MATCH);
        fgsRule.setCondition(objectMapper.readTree("{\"requireGranularFgsPermissionAndServiceType\":true}"));
        fgsRule.setTargetMarkets(Collections.singletonList("GLOBAL"));

        Map<String, SdkCatalogModel> byCode = new HashMap<String, SdkCatalogModel>();
        byCode.put(openai.getSdkCode(), openai);
        byCode.put(applovin.getSdkCode(), applovin);
        byCode.put(stripe.getSdkCode(), stripe);
        RuleEngineSnapshot snapshot = testSnapshot(
                "2026.12.6",
                Instant.now(),
                Arrays.asList(openai, applovin, stripe),
                byCode,
                Arrays.asList(aiRule, payRule, eeaCmpRule, fgsRule),
                Collections.emptyMap());

        // 1. iOS 已确认 AI 披露 + 已配 external-purchase-link + 未选 EEA 市场：应全部通过，不误报 AI/Pay/EEA
        ScanFacts iosPassReq = new ScanFacts();
        iosPassReq.setPlatform("ios");
        iosPassReq.setAppIdentifier("com.demo.clean");
        iosPassReq.setBusinessGoodsType(ComplianceEngineConstant.GOODS_DIGITAL);
        iosPassReq.setHasAiDataSharingDisclosure(Boolean.TRUE);
        iosPassReq.setEntitlements(Collections.singletonList("com.apple.developer.storekit.external-purchase-link"));
        iosPassReq.setRawDependencies(Arrays.asList("OpenAI", "Stripe", "AppLovinSDK"));
        SdkFingerprintMatcher.MatchResult iosMatch =
                matcher.match("ios", iosPassReq.getRawDependencies(), snapshot);
        ComplianceRuleEngine.EvaluationResult iosEval =
                ruleEngine.evaluate(iosPassReq, iosMatch.getDetectedSdks(), null, snapshot, "zh");
        Assertions.assertTrue(iosEval.getFindings().isEmpty());

        // 2. 显式选择 EEA 且使用 AppLovin MAX 无 CMP：应命中 AD_EEA_CONSENT_MODE_V2_MISSING
        iosPassReq.setTargetMarkets(Collections.singletonList("EEA"));
        ComplianceRuleEngine.EvaluationResult eeaEval =
                ruleEngine.evaluate(iosPassReq, iosMatch.getDetectedSdks(), null, snapshot, "zh");
        List<String> eeaCodes = eeaEval.getFindings().stream().map(ComplianceFindingVO::getRuleCode).toList();
        Assertions.assertTrue(eeaCodes.contains("AD_EEA_CONSENT_MODE_V2_MISSING"));

        // 3. Android 存在某个 Service 漏配 foregroundServiceType（hasServiceMissingFgsType=true）：应命中
        ScanFacts androidReq = new ScanFacts();
        androidReq.setPlatform("android");
        androidReq.setAppIdentifier("com.demo.fgs");
        androidReq.setPermissions(Arrays.asList(
                "android.permission.FOREGROUND_SERVICE",
                "android.permission.FOREGROUND_SERVICE_DATA_SYNC"));
        androidReq.setForegroundServiceTypes(Collections.singletonList("dataSync"));
        androidReq.setHasServiceMissingFgsType(Boolean.TRUE);
        ComplianceRuleEngine.EvaluationResult fgsEval =
                ruleEngine.evaluate(androidReq, Collections.emptyList(), null, snapshot, "zh");
        List<String> fgsCodes = fgsEval.getFindings().stream().map(ComplianceFindingVO::getRuleCode).toList();
        Assertions.assertTrue(fgsCodes.contains("ANDROID_FGS_TYPE_MISMATCH"));

        // 4. SemVer 预发布版本与超长构建号应安全解析，不拼错或抛异常
        Assertions.assertEquals(0, matcher.compareSemVer("12.0.0-beta2", "12.0.0"));
        Assertions.assertTrue(matcher.compareSemVer("12.0.0-beta2", "12.0.1") < 0);
        Assertions.assertTrue(matcher.compareSemVer("12.0.999999999999", "12.0.1") > 0);
    }

    private RuleEngineSnapshot buildTestSnapshot() throws Exception {
        SdkCatalogModel stripe = new SdkCatalogModel();
        stripe.setId(1L);
        stripe.setSdkCode("stripe_sdk");
        stripe.setSdkName("Stripe Mobile SDK");
        stripe.setSdkCategory(ComplianceEngineConstant.CATEGORY_THIRD_PARTY_PAYMENT);
        configureSdk(stripe, "iosFrameworks", "StripePaymentSheet");
        setPractice(stripe, "PaymentInfo", "AppFunctionality", false, true);
        setBaseline(stripe, "23.25.0");

        SdkCatalogModel fbLogin = new SdkCatalogModel();
        fbLogin.setId(2L);
        fbLogin.setSdkCode("facebook_login");
        fbLogin.setSdkName("Facebook Login");
        fbLogin.setSdkCategory(ComplianceEngineConstant.CATEGORY_SOCIAL_LOGIN);
        configureSdk(fbLogin, "iosFrameworks", "FBSDKLoginKit");
        setBaseline(fbLogin, "17.0.0");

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
        siwaRule.setEvaluatorType(ComplianceEngineConstant.EVAL_BOOLEAN_CONFIG_CONFLICT);
        siwaRule.setCondition(objectMapper.readTree(
                "{\"whenQuestionnaireTrue\":\"usesThirdPartyPrimaryLogin\",\"unlessFlagTrue\":\"hasAppleLoginException\","
                        + "\"requireQuestionnaireTrue\":\"hasEquivalentLogin\"}"));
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

        return testSnapshot(
                "2026.11.1",
                Instant.now(),
                Arrays.asList(stripe, fbLogin),
                byCode,
                Arrays.asList(payRule, siwaRule, eeaDsaRule),
                i18n);
    }

    private static void configureSdk(SdkCatalogModel sdk, String ecosystem, String identifier) {
        Fingerprint fp = new Fingerprint("both", ecosystem, "EXACT", identifier, "DOC");
        List<Fingerprint> fingerprints = List.of(fp);
        List<VersionRule> versions = List.of();
        List<Practice> practices = List.of();
        List<Policy> policies = List.of();
        Source source = new Source("DOC", "https://example.org", null, Instant.EPOCH);
        List<Source> sources = List.of(source);
        sdk.setSources(sources);
        sdk.setFingerprints(fingerprints);
        sdk.setVersionRules(versions);
        sdk.setPractices(practices);
        sdk.setPolicies(policies);
    }

    private static void setBaseline(SdkCatalogModel sdk, String version) {
        VersionRule rule = new VersionRule("ios", "BASELINE", version, "test", null, null, "DOC");
        List<VersionRule> rules = List.of(rule);
        sdk.setVersionRules(rules);
    }

    private static void setPractice(SdkCatalogModel sdk, String data, String purpose, boolean tracking, boolean linked) {
        List<String> purposes = List.of("NSPrivacyCollectedDataTypePurpose" + purpose);
        Practice apple = new Practice("ios", "NSPrivacyCollectedDataType" + data, purposes, true, null, tracking,
                linked, "UNCONFIRMED", "test", "DOC");
        List<Practice> practices = new ArrayList<>();
        practices.add(apple);
        if ("PaymentInfo".equals(data)) {
            List<String> usage = List.of("APP_FUNCTIONALITY");
            Practice google = new Practice("android", "USER_PAYMENT_INFO", usage, true, false, null, null,
                    "UNCONFIRMED", "test", "DOC");
            practices.add(google);
        }
        sdk.setPractices(practices);
    }

    private static RuleEngineSnapshot testSnapshot(String version, Instant loadedAt, List<SdkCatalogModel> sdks,
            Map<String, SdkCatalogModel> index, List<RuleDefinitionModel> rules,
            Map<Long, Map<String, RuleI18nModel>> texts) {
        List<RuleCategoryModel> categories = List.of();
        List<TrademarkCatalogModel> brands = List.of();
        List<PolicyLibrary.Source> sources = List.of();
        List<PolicyLibrary.Clause> clauses = List.of();
        List<PolicyLibrary.Requirement> requirements = List.of();
        List<PolicyLibrary.Checkpoint> checkpoints = List.of();
        List<PolicyLibrary.CheckpointRule> links = List.of();
        PolicyLibrary policies = new PolicyLibrary(sources, clauses, requirements, checkpoints, links);
        return new RuleEngineSnapshot(version, "test-digest", "test-executor", loadedAt, sdks, index, categories, rules, texts, brands, policies, null);
    }
}
