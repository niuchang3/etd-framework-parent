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
        Assertions.assertTrue(artifacts.getGoogleDataSafetyCsv().contains("PSL_DATA_TYPE_COLLECTED,USER_PAYMENT_INFO,TRUE"));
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
