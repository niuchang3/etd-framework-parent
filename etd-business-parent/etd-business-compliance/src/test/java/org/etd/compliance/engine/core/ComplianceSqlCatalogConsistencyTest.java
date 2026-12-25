package org.etd.compliance.engine.core;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.etd.compliance.engine.config.ComplianceProbeProperties;
import org.etd.compliance.engine.constant.CheckStatus;
import org.etd.compliance.engine.constant.CollectionIssue;
import org.etd.compliance.engine.constant.CollectionStatus;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.constant.EvidenceCode;
import org.etd.compliance.engine.constant.EvidenceScope;
import org.etd.compliance.engine.constant.EvidenceSource;
import org.etd.compliance.engine.constant.RuleConditionProfile;
import org.etd.compliance.engine.controller.dto.EvidenceInputDTO;
import org.etd.compliance.engine.controller.dto.ScanRequestDTO;
import org.etd.compliance.engine.controller.vo.AppAdsTxtProbeVO;
import org.etd.compliance.engine.controller.vo.ArtifactsBundleVO;
import org.etd.compliance.engine.controller.vo.ComplianceFindingVO;
import org.etd.compliance.engine.controller.vo.DetectedSdkVO;
import org.etd.compliance.engine.controller.vo.RemediationItemVO;
import org.etd.compliance.engine.controller.vo.ScanReportVO;
import org.etd.compliance.engine.controller.vo.StoreApiProbeVO;
import org.etd.compliance.engine.entity.ComplianceScanHistoryEntity;
import org.etd.compliance.engine.evaluator.RuleConditions;
import org.etd.compliance.engine.evaluator.RuleContext;
import org.etd.compliance.engine.evaluator.RuleDecision;
import org.etd.compliance.engine.evaluator.RuleEvaluator;
import org.etd.compliance.engine.evaluator.RulePrerequisites;
import org.etd.compliance.engine.mapper.ComplianceScanHistoryMapper;
import org.etd.compliance.engine.mapper.ComplianceUnknownSdkStatMapper;
import org.etd.compliance.engine.model.AppleSdkList;
import org.etd.compliance.engine.model.PolicyLibrary;
import org.etd.compliance.engine.model.RuleCategoryModel;
import org.etd.compliance.engine.model.RuleDefinitionModel;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.model.RuleI18nModel;
import org.etd.compliance.engine.model.RuleValidationResult;
import org.etd.compliance.engine.model.ScanFacts;
import org.etd.compliance.engine.model.SdkCatalogModel;
import org.etd.compliance.engine.model.TrademarkCatalogModel;
import org.etd.compliance.engine.service.ComplianceScanService;
import org.etd.framework.common.core.exception.ApiRuntimeException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

/** 真实加载 compliance.sql 与 compliance_data.sql，回归校验全量 SDK 与规则的一致性。 */
class ComplianceSqlCatalogConsistencyTest {

    private static final String TARGET_RULE = "STORE_ANDROID_TARGET_SDK_LOW";
    private static final String POLICY_RULE = "PRIVACY_POLICY_URL_UNREACHABLE";
    private static final TypeReference<List<String>> LIST_STRING_TYPE =
            new TypeReference<List<String>>() { };

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final SdkFingerprintMatcher matcher = new SdkFingerprintMatcher();
    private final RuleEvaluatorRegistry registry = new RuleEvaluatorRegistry();
    private final ComplianceRuleEngine ruleEngine = new ComplianceRuleEngine(registry);
    private final ArtifactGenerator artifactGenerator = new ArtifactGenerator();

    private static final String CURRENT_BUILD = "release-two";
    private static final String PERMISSION_RULE = "PERM_ANDROID_SMS_CALL_LOG";

    private final RuleConfigurationValidator validator = new RuleConfigurationValidator(registry);

    @Test
    void enabledCatalogPassesConfigurationValidation() throws Exception {
        try (Connection conn = openH2WithComplianceSql()) {
            RuleEngineSnapshot snapshot = buildSnapshotFromDatabase(conn);
            RuleValidationResult validation = validator.validate(snapshot);
            Assertions.assertTrue(validation.isValid(), validation.getErrors().toString());
            Assertions.assertEquals(snapshot.getRules().size(), validation.getRuleCount());
            Assertions.assertTrue(validation.getWarnings().stream().anyMatch(i -> i.message().contains("重复计分")));
        }
    }

    @Test
    void registryAndConditionProfilesAgree() {
        Map<String, Set<Set<String>>> profiles = new HashMap<>();
        for (RuleConditionProfile profile : RuleConditionProfile.values()) {
            Set<Set<String>> branches = profiles.computeIfAbsent(profile.getType(), key -> new HashSet<>());
            Assertions.assertTrue(branches.add(profile.getKeys()), profile.getType());
            Assertions.assertEquals(profile.getFields().size(), profile.getKeys().size());
        }
        Assertions.assertEquals(registry.getRegisteredTypes(), profiles.keySet());
    }

    @Test
    void xAdsQuestionnaireBindsExplicitFalse() {
        EvidenceInputDTO answer = observation(EvidenceCode.HAS_X_ADS_PRIVACY_SIGNALS, EvidenceSource.QUESTIONNAIRE,
                CollectionStatus.COMPLETE, false, CURRENT_BUILD);
        ScanFacts facts = resolve(answer);
        Assertions.assertEquals(Boolean.FALSE, facts.getHasXAdsPrivacySignals());
        Assertions.assertNull(facts.getUsPrivacySignalConfigured());
    }

    private static final String X_ADS_RULE = "X_ADS_RDU_AND_PRIVACY_COMPLIANCE";

    private RuleDefinitionModel ruleByCode(RuleEngineSnapshot snapshot, String code) {
        return snapshot.getRules().stream().filter(rule -> code.equals(rule.getRuleCode())).findFirst().orElseThrow();
    }

    @Test
    void configurationErrorsAreLocatedAndCollected() throws Exception {
        try (Connection conn = openH2WithComplianceSql()) {
            RuleEngineSnapshot snapshot = buildSnapshotFromDatabase(conn);
            RuleDefinitionModel target = ruleByCode(snapshot, TARGET_RULE);
            target.setPillar("INVALID");
            target.setSeverity("INVALID");
            target.setOfficialDocUrl("invalid");
            List<String> markets = List.of("GLOBAL", "US");
            target.setTargetMarkets(markets);
            snapshot.resolveI18n(target.getId(), "zh").setSummary("{{unsupported}}");
            ruleByCode(snapshot, POLICY_RULE).setEvaluatorType("UNREGISTERED");
            RuleValidationResult result = validator.validate(snapshot);
            List<String> fields = result.getErrors().stream().map(RuleValidationResult.Issue::field).toList();
            List<String> expected = List.of("pillar", "severity", "targetMarkets", "officialDocUrl",
                    "i18n.zh", "evaluatorType");
            Assertions.assertTrue(fields.containsAll(expected), fields.toString());
        }
    }

    @Test
    void contradictoryFlagsBlockOnlyOverlappingScopes() throws Exception {
        try (Connection conn = openH2WithComplianceSql()) {
            RuleEngineSnapshot snapshot = buildSnapshotFromDatabase(conn);
            RuleDefinitionModel required = ruleByCode(snapshot, "PRIVACY_EEA_DSA_TRADER_REQUIRED");
            RuleDefinitionModel forbidden = ruleByCode(snapshot, "ANDROID_DEBUGGABLE_ENABLED");
            JsonNode opposite = objectMapper.readTree("{\"forbiddenTrueFlag\":\"hasDsaTraderVerified\"}");
            forbidden.setCondition(opposite);
            forbidden.setPlatform(required.getPlatform());
            List<String> us = List.of("US");
            forbidden.setTargetMarkets(us);
            List<RuleDefinitionModel> rules = List.of(forbidden, required);
            RuleValidationResult result = new RuleValidationResult("test", rules.size());
            RuleReachability.checkOpposingFlags(rules, result);
            Assertions.assertTrue(result.isValid());
            forbidden.setTargetMarkets(required.getTargetMarkets());
            RuleReachability.checkOpposingFlags(rules, result);
            Assertions.assertFalse(result.isValid());
            Assertions.assertTrue(result.getErrors().getFirst().message().contains(forbidden.getRuleCode()));
        }
    }

    @Test
    void invalidConditionsNeverReachEvaluation() throws Exception {
        try (Connection conn = openH2WithComplianceSql()) {
            RuleEngineSnapshot snapshot = buildSnapshotFromDatabase(conn);
            assertRejected(snapshot, TARGET_RULE, "{}", "condition");
            assertRejected(snapshot, TARGET_RULE, "{\"minTargetSdk\":36,\"typo\":true}", "condition.typo");
            assertRejected(snapshot, TARGET_RULE, "{\"minTargetSdk\":\"36\"}", "condition.minTargetSdk");
            assertRejected(snapshot, TARGET_RULE, "{\"minTargetSdk\":0}", "condition.minTargetSdk");
            assertRejected(snapshot, X_ADS_RULE,
                    "{\"hasAnySdk\":[\"absent\"],\"requireFlagFalse\":\"hasXAdsPrivacySignals\"}", "condition.hasAnySdk");
            assertRejected(snapshot, X_ADS_RULE,
                    "{\"hasAnySdk\":[\"x_ads_sdk\"],\"requireFlagFalse\":\"targetMarkets\"}", "condition.requireFlagFalse");
            assertRejected(snapshot, "PRIVACY_US_GPC_SIGNAL_SUPPORT",
                    "{\"whenHasAnySdkCategory\":[\"ATTRIBUTION\"],\"requireQuestionnaireTrue\":\"hasUsGpcSignalSupport\"}",
                    "condition.whenHasAnySdkCategory");
            assertRejected(snapshot, "PAY_APPLE_312_SUBSCRIPTION_CHECK",
                    "{\"whenQuestionnaireTrue\":\"hasSubscriptionModel\",\"requireQuestionnaireTrue\":\"hasSubscriptionModel\"}",
                    "condition.requireQuestionnaireTrue");
        }
    }

    private void assertRejected(RuleEngineSnapshot snapshot, String code, String json, String field) throws Exception {
        RuleDefinitionModel rule = ruleByCode(snapshot, code);
        JsonNode original = rule.getCondition();
        JsonNode invalid = objectMapper.readTree(json);
        rule.setCondition(invalid);
        RuleValidationResult result = validator.validate(snapshot);
        rule.setCondition(original);
        boolean found = result.getErrors().stream().anyMatch(i -> code.equals(i.ruleCode()) && field.equals(i.field()));
        Assertions.assertTrue(found, code + " " + json + " " + result.getErrors());
    }

    @Test
    void invalidXAdsBlocksStartupAndRefreshEvenAfterSuccessfulPreview() throws Exception {
        try (Connection conn = openH2WithComplianceSql()) {
            RuleEngineSnapshot active = buildSnapshotFromDatabase(conn);
            RuleEngineSnapshot next = buildSnapshotFromDatabase(conn);
            RuleSnapshotLoader loader = Mockito.mock(RuleSnapshotLoader.class);
            Mockito.when(loader.load()).thenReturn(active, next);
            Mockito.when(loader.loadWorking()).thenReturn(next);
            RuleEngineSnapshotManager manager = new RuleEngineSnapshotManager(loader, validator);
            manager.init();
            RuleEngineSnapshotManager.Inspection preview = manager.validate();
            Assertions.assertTrue(preview.validation().isValid());
            Assertions.assertFalse(preview.applied());
            Assertions.assertSame(active, manager.getSnapshot());
            RuleDefinitionModel rule = ruleByCode(next, X_ADS_RULE);
            JsonNode original = rule.getCondition();
            JsonNode invalid = objectMapper.readTree(
                    "{\"hasSdkCode\":\"x_ads_sdk\",\"requireFlagFalse\":\"usPrivacySignalConfigured\"}");
            rule.setCondition(invalid);
            RuleEngineSnapshotManager.Inspection failed = manager.reload();
            Assertions.assertFalse(failed.applied());
            Assertions.assertEquals(X_ADS_RULE, failed.validation().getErrors().getFirst().ruleCode());
            Assertions.assertSame(active, manager.getSnapshot());
            RuleEngineSnapshotManager cold = new RuleEngineSnapshotManager(loader, validator);
            Assertions.assertThrows(IllegalStateException.class, cold::init);
            rule.setCondition(original);
            Assertions.assertTrue(manager.reload().applied());
            Assertions.assertSame(next, manager.getSnapshot());
        }
    }

    @Test
    void xAdsRequiresIndependentEvidenceInBothMarkets() throws Exception {
        try (Connection conn = openH2WithComplianceSql()) {
            RuleEngineSnapshot snapshot = buildSnapshotFromDatabase(conn);
            ScanFacts facts = new ScanFacts();
            facts.setPlatform(ComplianceEngineConstant.PLATFORM_ANDROID);
            facts.setUsPrivacySignalConfigured(true);
            List<String> dependencies = List.of("react-native-twitter-ads:3.5.0");
            facts.setRawDependencies(dependencies);
            for (String market : List.of("US", "EEA")) {
                List<String> selected = List.of(market);
                facts.setTargetMarkets(selected);
                facts.setHasXAdsPrivacySignals(null);
                assertXAds(snapshot, facts, CheckStatus.UNKNOWN);
                facts.setHasXAdsPrivacySignals(false);
                assertXAds(snapshot, facts, CheckStatus.FAILED);
                facts.setHasXAdsPrivacySignals(true);
                assertXAds(snapshot, facts, CheckStatus.PASSED);
            }
            List<String> outside = List.of("JP");
            facts.setTargetMarkets(outside);
            assertXAds(snapshot, facts, CheckStatus.NOT_APPLICABLE);
            List<String> usa = List.of("US");
            facts.setTargetMarkets(usa);
            List<String> empty = List.of();
            facts.setRawDependencies(empty);
            assertXAds(snapshot, facts, CheckStatus.NOT_APPLICABLE);
        }
    }

    private void assertXAds(RuleEngineSnapshot snapshot, ScanFacts facts, CheckStatus status) {
        SdkFingerprintMatcher.MatchResult match = matcher.match(facts.getPlatform(), facts.getRawDependencies(), snapshot);
        ComplianceRuleEngine.EvaluationResult result = ruleEngine.evaluate(facts, match.getDetectedSdks(), null, snapshot, "zh");
        assertCheck(result, X_ADS_RULE, status);
    }

    private EvidenceInputDTO observation(EvidenceCode field, EvidenceSource source, CollectionStatus status,
            Object value, String build) {
        JsonNode json = value == null ? null : objectMapper.valueToTree(value);
        Instant time = Instant.parse("2026-12-21T00:00:00Z");
        EvidenceScope scope = switch (source) {
            case BINARY -> EvidenceScope.APK;
            case PROJECT_CONFIG -> EvidenceScope.GRADLE_RUNTIME;
            case QUESTIONNAIRE -> EvidenceScope.FORM;
            default -> EvidenceScope.PUBLIC_LISTING;
        };
        CollectionIssue issue = switch (status) {
            case PARTIAL -> CollectionIssue.LIMITED_SCOPE;
            case COLLECTION_FAILED -> CollectionIssue.PARSE_FAILED;
            case NOT_COLLECTED -> CollectionIssue.MISSING_INPUT;
            default -> null;
        };
        return new EvidenceInputDTO(field, source, scope, issue, status, json, "AndroidManifest.xml", time,
                "web-2.1", build, "2.0");
    }

    private ScanFacts resolve(EvidenceInputDTO... items) {
        ScanRequestDTO request = new ScanRequestDTO();
        request.setEvidenceProtocolVersion(ComplianceEngineConstant.EVIDENCE_PROTOCOL_VERSION);
        request.setPlatform("android");
        request.setAppIdentifier("org.demo.evidence");
        request.setAppVersion("2.0");
        request.setBuildIdentifier(CURRENT_BUILD);
        List<EvidenceInputDTO> inputs = List.of(items);
        request.setEvidence(inputs);
        return EvidenceResolver.resolve(request);
    }

    @Test
    void shouldDistinguishAbsentEmptyIncompleteAndFailedPermissionCollection() throws Exception {
        try (Connection conn = openH2WithComplianceSql()) {
            RuleEngineSnapshot snapshot = buildSnapshotFromDatabase(conn);
            List<String> empty = List.of();
            EvidenceInputDTO complete = observation(EvidenceCode.PERMISSIONS, EvidenceSource.BINARY,
                    CollectionStatus.COMPLETE, empty, CURRENT_BUILD);
            EvidenceInputDTO partial = observation(EvidenceCode.PERMISSIONS, EvidenceSource.BINARY,
                    CollectionStatus.PARTIAL, empty, CURRENT_BUILD);
            EvidenceInputDTO failed = observation(EvidenceCode.PERMISSIONS, EvidenceSource.BINARY,
                    CollectionStatus.COLLECTION_FAILED, null, CURRENT_BUILD);
            EvidenceInputDTO target = observation(EvidenceCode.TARGET_SDK_VERSION, EvidenceSource.BINARY,
                    CollectionStatus.COMPLETE, 36, CURRENT_BUILD);
            assertPermission(snapshot, resolve(), CheckStatus.UNKNOWN);
            assertPermission(snapshot, resolve(complete), CheckStatus.PASSED);
            assertPermission(snapshot, resolve(partial), CheckStatus.UNKNOWN);
            ScanFacts facts = resolve(failed, target);
            ComplianceRuleEngine.EvaluationResult result = evaluate(snapshot, facts, null);
            assertCheck(result, PERMISSION_RULE, CheckStatus.ERROR);
            assertCheck(result, TARGET_RULE, CheckStatus.PASSED);
            Assertions.assertEquals(CollectionStatus.COLLECTION_FAILED, facts.getEvidence().status(EvidenceCode.PERMISSIONS));
        }
    }

    private void assertPermission(RuleEngineSnapshot snapshot, ScanFacts facts, CheckStatus status) {
        ComplianceRuleEngine.EvaluationResult result = evaluate(snapshot, facts, null);
        assertCheck(result, PERMISSION_RULE, status);
    }

    @Test
    void shouldKeepBothSourcesOnConflictAndExcludeOtherBuilds() throws Exception {
        try (Connection conn = openH2WithComplianceSql()) {
            RuleEngineSnapshot snapshot = buildSnapshotFromDatabase(conn);
            EvidenceInputDTO original = observation(EvidenceCode.TARGET_SDK_VERSION, EvidenceSource.BINARY,
                    CollectionStatus.COMPLETE, 33, CURRENT_BUILD);
            EvidenceInputDTO answer = observation(EvidenceCode.TARGET_SDK_VERSION, EvidenceSource.QUESTIONNAIRE,
                    CollectionStatus.COMPLETE, 36, CURRENT_BUILD);
            EvidenceInputDTO old = observation(EvidenceCode.TARGET_SDK_VERSION, EvidenceSource.BINARY,
                    CollectionStatus.COMPLETE, 31, "release-one");
            ScanFacts facts = resolve(original, answer, old);
            Assertions.assertNull(facts.getTargetSdkVersion());
            Assertions.assertEquals(CollectionStatus.CONFLICT, facts.getEvidence().status(EvidenceCode.TARGET_SDK_VERSION));
            Assertions.assertEquals(3, facts.getEvidence().getReportEvidence().size());
            Assertions.assertFalse(facts.getEvidence().getReportEvidence().getLast().currentBuild());
            assertCheck(evaluate(snapshot, facts, null), TARGET_RULE, CheckStatus.UNKNOWN);
            Assertions.assertNull(resolve(answer, original).getTargetSdkVersion());
            Assertions.assertNull(resolve(old).getTargetSdkVersion());
            Assertions.assertEquals(36, resolve(old, answer).getTargetSdkVersion());
            Assertions.assertEquals(33, resolve(original, old).getTargetSdkVersion());
        }
    }

    @Test
    void binaryModeAloneCannotSuppressTheNativeAlignmentReview() throws Exception {
        try (Connection conn = openH2WithComplianceSql()) {
            RuleEngineSnapshot snapshot = buildSnapshotFromDatabase(conn);
            List<String> abis = List.of("arm64-v8a");
            EvidenceInputDTO nativeLibs = observation(EvidenceCode.NATIVE_ABIS, EvidenceSource.BINARY,
                    CollectionStatus.COMPLETE, abis, CURRENT_BUILD);
            ScanFacts incomplete = resolve(nativeLibs);
            incomplete.setInputMode(ComplianceEngineConstant.INPUT_MODE_BINARY);
            String rule = "ANDROID_16KB_PAGE_SIZE_CHECK";
            checkScenario(snapshot, incomplete, null, rule, CheckStatus.MANUAL_REVIEW);
            List<String> aligned = List.of();
            EvidenceInputDTO elf = observation(EvidenceCode.UNALIGNED16_KB_SO_LIBS, EvidenceSource.BINARY,
                    CollectionStatus.COMPLETE, aligned, CURRENT_BUILD);
            ScanFacts complete = resolve(nativeLibs, elf);
            complete.setInputMode(ComplianceEngineConstant.INPUT_MODE_BINARY);
            checkScenario(snapshot, complete, null, rule, CheckStatus.NOT_APPLICABLE);
        }
    }

    @Test
    void completeLockfileCannotExcludeDependenciesFromOtherSources() throws Exception {
        try (Connection conn = openH2WithComplianceSql()) {
            RuleEngineSnapshot snapshot = buildSnapshotFromDatabase(conn);
            List<String> empty = List.of();
            EvidenceInputDTO file = observation(EvidenceCode.RAW_DEPENDENCIES, EvidenceSource.PROJECT_CONFIG,
                    CollectionStatus.COMPLETE, empty, CURRENT_BUILD);
            ScanFacts scoped = resolve(file);
            Assertions.assertEquals(CollectionStatus.COMPLETE, scoped.getEvidence().status(EvidenceCode.RAW_DEPENDENCIES));
            checkScenario(snapshot, scoped, null, BILLING_RULE, CheckStatus.UNKNOWN);
            EvidenceInputDTO binary = observation(EvidenceCode.RAW_DEPENDENCIES, EvidenceSource.BINARY,
                    CollectionStatus.COMPLETE, empty, CURRENT_BUILD);
            ScanFacts full = resolve(binary);
            checkScenario(snapshot, full, null, BILLING_RULE, CheckStatus.NOT_APPLICABLE);
        }
    }

    @Test
    void shouldRetainMultipleSdkVersionsWithoutDependingOnTheirOrder() throws Exception {
        try (Connection conn = openH2WithComplianceSql()) {
            RuleEngineSnapshot snapshot = buildSnapshotFromDatabase(conn);
            List<String> versions = List.of("com.android.billingclient_billing:9.0.0", "com.android.billingclient_billing:5.2.0");
            verifyVersions(snapshot, versions);
            List<String> reversed = versions.reversed();
            verifyVersions(snapshot, reversed);
        }
    }

    private void verifyVersions(RuleEngineSnapshot snapshot, List<String> versions) {
        EvidenceInputDTO dependencies = observation(EvidenceCode.RAW_DEPENDENCIES, EvidenceSource.PROJECT_CONFIG,
                CollectionStatus.COMPLETE, versions, CURRENT_BUILD);
        ScanFacts facts = resolve(dependencies);
        SdkFingerprintMatcher.MatchResult match = matcher.match(facts.getPlatform(), facts.getRawDependencies(), snapshot);
        DetectedSdkVO sdk = match.getDetectedSdks().getFirst();
        Assertions.assertEquals(2, sdk.getDetectedVersions().size());
        Assertions.assertEquals("5.2.0", sdk.getDetectedVersion());
        ComplianceRuleEngine.EvaluationResult result =
                ruleEngine.evaluate(facts, match.getDetectedSdks(), null, snapshot, "zh");
        assertCheck(result, "ANDROID_PLAY_BILLING_LIBRARY_MIN_VERSION", CheckStatus.FAILED);
    }

    @Test
    void shouldRejectInvalidValuesAndProtectPersistedEvidence() throws Exception {
        EvidenceInputDTO wrongType = observation(EvidenceCode.DEBUGGABLE, EvidenceSource.BINARY,
                CollectionStatus.COMPLETE, "false", CURRENT_BUILD);
        EvidenceInputDTO forged = observation(EvidenceCode.STORE_TITLE, EvidenceSource.PUBLIC_STORE,
                CollectionStatus.COMPLETE, "Not from a store", CURRENT_BUILD);
        Assertions.assertThrows(ApiRuntimeException.class, () -> resolve(wrongType));
        Assertions.assertThrows(ApiRuntimeException.class, () -> resolve(forged));
        EvidenceInputDTO contact = observation(EvidenceCode.DEVELOPER_CONTACT_EMAIL, EvidenceSource.QUESTIONNAIRE,
                CollectionStatus.COMPLETE, "developer@example.com", CURRENT_BUILD);
        EvidenceInputDTO disabled = observation(EvidenceCode.DEBUGGABLE, EvidenceSource.BINARY,
                CollectionStatus.COMPLETE, false, CURRENT_BUILD);
        ScanFacts facts = resolve(contact, disabled);
        Assertions.assertEquals(Boolean.FALSE, facts.getDebuggable());
        Assertions.assertNull(facts.getEvidence().getReportEvidence().getFirst().value());
        String json = objectMapper.findAndRegisterModules().writeValueAsString(facts.getEvidence().getHistorySnapshot());
        Assertions.assertFalse(json.contains("developer@example.com"));
        Assertions.assertTrue(json.contains("debuggable"));
    }

    @Test
    void shouldLeaveUnverifiedDataSafetyAnswersBlank() throws Exception {
        try (Connection conn = openH2WithComplianceSql()) {
            RuleEngineSnapshot snapshot = buildSnapshotFromDatabase(conn);
            ScanFacts facts = resolve();
            List<DetectedSdkVO> sdks = List.of();
            ArtifactsBundleVO artifacts = artifactGenerator.generate(facts, sdks, snapshot);
            String[] lines = artifacts.getGoogleDataSafetyCsv().split("\n");
            Assertions.assertTrue(lines[1].endsWith(","));
            Assertions.assertTrue(lines[2].endsWith(","));
            Assertions.assertTrue(lines[3].endsWith(","));
        }
    }

    @Test
    void shouldPreserveMeasuredRatesIncludingZero() {
        ScanFacts facts = resolve();
        StoreApiProbeVO store = new StoreApiProbeVO();
        store.setProvider(ComplianceEngineConstant.STORE_API_GOOGLE_PLAY);
        store.setConnected(true);
        store.setVitalsWindowEnd(LocalDate.of(2026, 12, 10));
        store.setUserPerceivedCrashRate(0.0);
        store.setUserPerceivedAnrRate(0.001);
        OnlineEvidence online = new OnlineEvidence(facts.getEvidence(), CURRENT_BUILD, "2.0");
        online.addProbes(null, store);
        JsonNode rates = facts.getEvidence().getReportEvidence().getLast().value();
        Assertions.assertEquals(0.0, rates.required("userPerceivedCrashRate").doubleValue());
        Assertions.assertEquals(0.001, rates.required("userPerceivedAnrRate").doubleValue());
        Assertions.assertEquals(CollectionStatus.COMPLETE, facts.getEvidence().status(EvidenceCode.STORE_VITALS));
    }

    @Test
    void shouldKeepPublishedMetadataSeparateFromPendingVersion() {
        ScanFacts facts = resolve();
        StoreApiProbeVO published = new StoreApiProbeVO();
        published.setConnected(true);
        published.setProvider(ComplianceEngineConstant.STORE_API_APPLE_PUBLIC);
        published.setStoreVersion("1.0");
        published.setStoreAppName("Last release");
        OnlineEvidence online = new OnlineEvidence(facts.getEvidence(), CURRENT_BUILD, "2.0");
        online.addProbes(null, published);
        Assertions.assertNull(facts.getStoreTitle());
        Assertions.assertEquals(CollectionStatus.NOT_COLLECTED, facts.getEvidence().status(EvidenceCode.STORE_TITLE));
        Assertions.assertFalse(facts.getEvidence().getObservations().getFirst().currentBuild());
        Assertions.assertEquals("1.0", facts.getEvidence().getObservations().getFirst().appVersion());
    }

    @Test
    void shouldClassifyEveryRuleExactlyOnceIncludingMissingAndExcludedInputs() throws Exception {
        try (Connection conn = openH2WithComplianceSql()) {
            RuleEngineSnapshot snapshot = buildSnapshotFromDatabase(conn);
            ScanFacts request = new ScanFacts();
            request.setPlatform("android");
            request.setAppIdentifier("org.demo.checks");
            ComplianceRuleEngine.EvaluationResult empty = evaluate(snapshot, request, null);
            assertCheck(empty, TARGET_RULE, CheckStatus.UNKNOWN);
            Assertions.assertEquals(0, empty.getStatusCounts().get(CheckStatus.PASSED));
            Assertions.assertEquals(0, empty.getStatusCounts().get(CheckStatus.FAILED));
            Assertions.assertEquals(0, empty.getStatusCounts().get(CheckStatus.ERROR));
            request.setTargetSdkVersion(36);
            assertCheck(evaluate(snapshot, request, null), TARGET_RULE, CheckStatus.PASSED);
            request.setTargetSdkVersion(33);
            assertCheck(evaluate(snapshot, request, null), TARGET_RULE, CheckStatus.FAILED);
            request.setPlatform("ios");
            ComplianceRuleEngine.EvaluationResult ios = evaluate(snapshot, request, null);
            assertCheck(ios, TARGET_RULE, CheckStatus.NOT_APPLICABLE);
            assertCheck(ios, "STORE_IOS_PRIVACY_MANIFEST_MISSING", CheckStatus.UNKNOWN);
            Assertions.assertEquals(0, ios.getStatusCounts().get(CheckStatus.PASSED));
            Assertions.assertTrue(ios.getFindings().isEmpty());
        }
    }

    @Test
    void shouldSeparateProbeFailureManualReviewAndDefinitiveHttpFailure() throws Exception {
        try (Connection conn = openH2WithComplianceSql()) {
            RuleEngineSnapshot snapshot = buildSnapshotFromDatabase(conn);
            ScanFacts request = new ScanFacts();
            request.setPlatform("android");
            request.setAppIdentifier("org.demo.checks");
            request.setTargetSdkVersion(36);
            List<String> categories = List.of("HEALTH");
            request.setVerticalCategories(categories);
            request.setPrivacyPolicyUrl("https://demo.example/privacy");
            AppAdsTxtProbeVO probe = new AppAdsTxtProbeVO();
            probe.setPrivacyPolicyError("timeout");
            ComplianceRuleEngine.EvaluationResult result = evaluate(snapshot, request, probe);
            assertCheck(result, POLICY_RULE, CheckStatus.ERROR);
            assertCheck(result, TARGET_RULE, CheckStatus.PASSED);
            assertCheck(result, "INDUSTRY_SPECIAL_VERTICAL_COMPLIANCE", CheckStatus.MANUAL_REVIEW);
            probe.setPrivacyPolicyHttpStatus(404);
            probe.setPrivacyPolicyError("HTTP 404");
            assertCheck(evaluate(snapshot, request, probe), POLICY_RULE, CheckStatus.FAILED);
            request.setSkipDomainProbe(true);
            assertCheck(evaluate(snapshot, request, null), POLICY_RULE, CheckStatus.UNKNOWN);
        }
    }

    @Test
    void shouldNotTreatAReachableJavascriptShellAsVerifiedPolicyContent() throws Exception {
        ComplianceProbeProperties properties = new ComplianceProbeProperties();
        DomainComplianceProber prober = new DomainComplianceProber(properties);
        Assertions.assertFalse(prober.hasReadableText("<div id=\"root\"></div><script>load()</script>"));
        Assertions.assertTrue(prober.hasReadableText("<p>Privacy policy and data usage</p>"));
        try (Connection conn = openH2WithComplianceSql()) {
            RuleEngineSnapshot snapshot = buildSnapshotFromDatabase(conn);
            ScanFacts request = new ScanFacts();
            request.setPlatform("ios");
            request.setAppIdentifier("org.demo.checks");
            request.setDeveloperEntityName("Demo");
            request.setPrivacyPolicyUrl("https://demo.example/privacy");
            AppAdsTxtProbeVO probe = new AppAdsTxtProbeVO();
            probe.setPrivacyPolicyReachable(true);
            probe.setPrivacyPolicyHttpStatus(200);
            ComplianceRuleEngine.EvaluationResult result = evaluate(snapshot, request, probe);
            assertCheck(result, POLICY_RULE, CheckStatus.PASSED);
            assertCheck(result, "STORE_DDA_114_ENTITY_CONSISTENCY", CheckStatus.UNKNOWN);
        }
    }

    @Test
    void shouldKeepUnknownDistinctFromExplicitFalseAndIsolateBrokenEvaluators() throws Exception {
        try (Connection conn = openH2WithComplianceSql()) {
            RuleEngineSnapshot snapshot = buildSnapshotFromDatabase(conn);
            ScanFacts request = new ScanFacts();
            request.setPlatform("android");
            request.setAppIdentifier("org.demo.checks");
            String code = "ANDROID_DEBUGGABLE_ENABLED";
            assertCheck(evaluate(snapshot, request, null), code, CheckStatus.UNKNOWN);
            request.setDebuggable(false);
            assertCheck(evaluate(snapshot, request, null), code, CheckStatus.PASSED);
            request.setDebuggable(true);
            assertCheck(evaluate(snapshot, request, null), code, CheckStatus.FAILED);
            for (RuleDefinitionModel rule : snapshot.getRules()) {
                if (TARGET_RULE.equals(rule.getRuleCode())) {
                    rule.setEvaluatorType("UNREGISTERED");
                }
            }
            ComplianceRuleEngine.EvaluationResult result = evaluate(snapshot, request, null);
            assertCheck(result, TARGET_RULE, CheckStatus.ERROR);
            assertCheck(result, code, CheckStatus.FAILED);
        }
    }

    private ComplianceRuleEngine.EvaluationResult evaluate(RuleEngineSnapshot snapshot,
            ScanFacts request, AppAdsTxtProbeVO probe) {
        List<DetectedSdkVO> sdks = List.of();
        ComplianceRuleEngine.EvaluationResult result = ruleEngine.evaluate(request, sdks, probe, snapshot, "zh");
        Set<String> codes = new HashSet<>();
        Map<CheckStatus, Integer> counts = new EnumMap<>(CheckStatus.class);
        for (ComplianceFindingVO check : result.getChecks()) {
            Assertions.assertTrue(codes.add(check.getRuleCode()), check.getRuleCode());
            counts.merge(check.getStatus(), 1, Integer::sum);
            if (check.getStatus() != CheckStatus.FAILED) {
                Assertions.assertNull(check.getSeverity());
                Assertions.assertNull(check.getRemediationStepsMd());
                Assertions.assertFalse(check.getSummary().isBlank());
            }
        }
        Assertions.assertEquals(snapshot.getRules().size(), codes.size());
        for (CheckStatus status : CheckStatus.values()) {
            Assertions.assertEquals(counts.getOrDefault(status, 0), result.getStatusCounts().get(status));
        }
        return result;
    }

    private void assertCheck(ComplianceRuleEngine.EvaluationResult result, String code, CheckStatus expected) {
        for (ComplianceFindingVO check : result.getChecks()) {
            if (code.equals(check.getRuleCode())) {
                Assertions.assertEquals(expected, check.getStatus(), code);
                return;
            }
        }
        Assertions.fail(code);
    }

    @Test
    void shouldNotPassOnPublicMetadataOrIncompleteStoreQueries() throws Exception {
        try (Connection conn = openH2WithComplianceSql()) {
            RuleEngineSnapshot snapshot = buildSnapshotFromDatabase(conn);
            ScanFacts request = new ScanFacts();
            request.setPlatform("ios");
            request.setAppIdentifier("org.demo.checks");
            List<DetectedSdkVO> sdks = List.of();
            StoreApiProbeVO store = new StoreApiProbeVO();
            store.setConnected(true);
            request.setHasIapInRelease(true);
            String iap = "IOS_ASC_21B_UNSUBMITTED_IAP";
            store.setProvider(ComplianceEngineConstant.STORE_API_APPLE_PUBLIC);
            ComplianceRuleEngine.EvaluationResult result = ruleEngine.evaluate(request, sdks, null, store, snapshot, "zh");
            assertCheck(result, iap, CheckStatus.UNKNOWN);
            store.setProvider(ComplianceEngineConstant.STORE_API_APPLE_ASC);
            result = ruleEngine.evaluate(request, sdks, null, store, snapshot, "zh");
            assertCheck(result, iap, CheckStatus.UNKNOWN);
            store.setIapQueryComplete(true);
            result = ruleEngine.evaluate(request, sdks, null, store, snapshot, "zh");
            assertCheck(result, iap, CheckStatus.UNKNOWN);
            request.setPlatform("android");
            String vitals = "ANDROID_PLAY_VITALS_BAD_BEHAVIOR";
            store.setProvider(ComplianceEngineConstant.STORE_API_GOOGLE_PLAY);
            store.setVitalsWindowEnd(LocalDate.of(2026, 12, 10));
            store.setUserPerceivedAnrRate(0.001D);
            result = ruleEngine.evaluate(request, sdks, null, store, snapshot, "zh");
            assertCheck(result, vitals, CheckStatus.UNKNOWN);
            store.setErrorMessage("timeout");
            result = ruleEngine.evaluate(request, sdks, null, store, snapshot, "zh");
            assertCheck(result, vitals, CheckStatus.ERROR);
        }
    }

    @Test
    void emptyWebFlagsCannotVerifyExternalChecks() throws Exception {
        try (Connection connection = openH2WithComplianceSql()) {
            RuleEngineSnapshot snapshot = buildSnapshotFromDatabase(connection);
            List<String> empty = List.of();
            EvidenceInputDTO web = observation(EvidenceCode.BINARY_HYGIENE_FLAGS, EvidenceSource.BINARY,
                    CollectionStatus.COMPLETE, empty, CURRENT_BUILD);
            List<String> ads = List.of("google_admob");
            EvidenceInputDTO sdk = observation(EvidenceCode.RAW_DEPENDENCIES, EvidenceSource.BINARY,
                    CollectionStatus.COMPLETE, ads, CURRENT_BUILD);
            ScanFacts facts = resolve(web, sdk);
            List<String> android = List.of("ANDROID_MIN_SDK_TOO_LOW", "ANDROID_LOGCAT_SENSITIVE_LOGGING",
                    "ANDROID_STALKERWARE_HIDDEN_LAUNCHER", "ANDROID_EXTERNAL_APK_SELF_UPDATE");
            List<String> ios = List.of("IOS_GUIDELINE_252_HOT_UPDATE_CODE", "IOS_GUIDELINE_21_IPV6_HARDCODED_IPV4",
                    "IOS_GUIDELINE_513_HEALTHKIT_AD_CONFLICT");
            List<String> both = List.of("AD_FAILED_RETRY_LOOP", "AD_SDK_INIT_BEFORE_CONSENT",
                    "AD_BACKGROUND_REQUEST_OR_SHOW", "STORE_REMOTE_CONFIG_REVIEW_SWITCH");
            assertExternalChecksUnknown(snapshot, facts, android, both);
            checkScenario(snapshot, facts, null, "ANDROID_TEST_ONLY_ENABLED", CheckStatus.PASSED);
            facts.setPlatform(ComplianceEngineConstant.PLATFORM_IOS);
            assertExternalChecksUnknown(snapshot, facts, ios, both);
            List<String> markers = List.of("REMOTE_CONFIG_REVIEW_SWITCH:fixture");
            EvidenceInputDTO detected = observation(EvidenceCode.BINARY_HYGIENE_FLAGS, EvidenceSource.BINARY,
                    CollectionStatus.COMPLETE, markers, CURRENT_BUILD);
            facts = resolve(detected);
            checkScenario(snapshot, facts, null, "STORE_REMOTE_CONFIG_REVIEW_SWITCH", CheckStatus.FAILED);
        }
    }

    private void assertExternalChecksUnknown(RuleEngineSnapshot snapshot, ScanFacts facts,
            List<String> platformRules, List<String> sharedRules) {
        SdkFingerprintMatcher.MatchResult match = matcher.match(facts.getPlatform(), facts.getRawDependencies(), snapshot);
        ComplianceRuleEngine.EvaluationResult result = ruleEngine.evaluate(facts, match.getDetectedSdks(), null, snapshot, "zh");
        for (String code : platformRules) {
            assertCheck(result, code, CheckStatus.UNKNOWN);
        }
        for (String code : sharedRules) {
            assertCheck(result, code, CheckStatus.UNKNOWN);
        }
    }

    @Test
    void primaryLoginRequiresAnApplicableObligationNotAnSdkOrEntitlement() throws Exception {
        try (Connection connection = openH2WithComplianceSql()) {
            RuleEngineSnapshot snapshot = buildSnapshotFromDatabase(connection);
            ScanFacts facts = new ScanFacts();
            facts.setPlatform("ios");
            List<String> dependencies = List.of("facebook_login");
            facts.setRawDependencies(dependencies);
            String code = "AUTH_APPLE_48_SIWA_REQUIRED";
            checkScenario(snapshot, facts, null, code, CheckStatus.UNKNOWN);
            facts.setUsesThirdPartyPrimaryLogin(false);
            checkScenario(snapshot, facts, null, code, CheckStatus.NOT_APPLICABLE);
            facts.setUsesThirdPartyPrimaryLogin(true);
            facts.setHasAppleLoginException(true);
            checkScenario(snapshot, facts, null, code, CheckStatus.NOT_APPLICABLE);
            facts.setHasAppleLoginException(false);
            checkScenario(snapshot, facts, null, code, CheckStatus.UNKNOWN);
            List<String> entitlements = List.of("com.apple.developer.applesignin");
            facts.setEntitlements(entitlements);
            facts.setHasEquivalentLogin(false);
            checkScenario(snapshot, facts, null, code, CheckStatus.FAILED);
            facts.setEntitlements(null);
            facts.setHasEquivalentLogin(true);
            checkScenario(snapshot, facts, null, code, CheckStatus.PASSED);
        }
    }

    @Test
    void accountDeletionWebRequirementDependsOnPlatformAndRoute() throws Exception {
        try (Connection connection = openH2WithComplianceSql()) {
            RuleEngineSnapshot snapshot = buildSnapshotFromDatabase(connection);
            ScanFacts facts = new ScanFacts();
            facts.setPlatform("ios");
            facts.setSupportsAccountCreation(true);
            facts.setHasAccountDeletionFlow(true);
            String code = "PRIVACY_ACCOUNT_DELETION_WEB_URL";
            checkScenario(snapshot, facts, null, code, CheckStatus.UNKNOWN);
            facts.setUsesWebAccountDeletion(false);
            checkScenario(snapshot, facts, null, code, CheckStatus.NOT_APPLICABLE);
            facts.setUsesWebAccountDeletion(true);
            checkScenario(snapshot, facts, null, code, CheckStatus.UNKNOWN);
            facts.setHasAccountDeletionWebUrl(false);
            checkScenario(snapshot, facts, null, code, CheckStatus.FAILED);
            checkScenario(snapshot, facts, null, "PRIVACY_ACCOUNT_DELETION_MISSING", CheckStatus.PASSED);
            facts.setHasAccountDeletionWebUrl(true);
            checkScenario(snapshot, facts, null, code, CheckStatus.PASSED);
            facts.setPlatform("android");
            facts.setUsesWebAccountDeletion(false);
            facts.setHasAccountDeletionWebUrl(false);
            checkScenario(snapshot, facts, null, code, CheckStatus.FAILED);
        }
    }

    @Test
    void billingDistinguishesNativeCoordinatesFromBridgeAndUnresolvedVersions() throws Exception {
        try (Connection connection = openH2WithComplianceSql()) {
            RuleEngineSnapshot snapshot = buildSnapshotFromDatabase(connection);
            ScanFacts facts = new ScanFacts();
            facts.setPlatform("android");
            String module = "com.android.billingclient:billing";
            String other = module + "-ktx:8.+";
            for (String unknown : List.of("in_app_purchase:3.1", "react-native-iap:14.0", "com.android.billingclient.",
                    module, module + ":8.+", module + ":${version}", module + ":8.0.0-beta01", "com.android.billingclient_billing:unknown")) {
                List<String> dependencies = List.of(unknown);
                facts.setRawDependencies(dependencies);
                checkScenario(snapshot, facts, null, BILLING_RULE, CheckStatus.UNKNOWN);
            }
            List<String> dependencies = List.of(module + "-fake:5.2.0", "in_app_purchase_extra:3.0");
            facts.setRawDependencies(dependencies);
            checkScenario(snapshot, facts, null, BILLING_RULE, CheckStatus.NOT_APPLICABLE);
            dependencies = List.of("META-INF/com.android.billingclient_billing.version:7.1.0", other);
            facts.setRawDependencies(dependencies);
            checkScenario(snapshot, facts, null, BILLING_RULE, CheckStatus.FAILED);
            dependencies = List.of(module + ":8.0.0", other);
            facts.setRawDependencies(dependencies);
            checkScenario(snapshot, facts, null, BILLING_RULE, CheckStatus.UNKNOWN);
            dependencies = List.of("react-native-iap:4.0", module + "-ktx:8.0.0");
            facts.setRawDependencies(dependencies);
            checkScenario(snapshot, facts, null, BILLING_RULE, CheckStatus.PASSED);
        }
    }

    @Test
    void partialProductsMustMatchTheReleaseAndCannotProveSubmission() throws Exception {
        try (Connection connection = openH2WithComplianceSql()) {
            RuleEngineSnapshot snapshot = buildSnapshotFromDatabase(connection);
            ScanFacts facts = new ScanFacts();
            facts.setPlatform("ios");
            facts.setHasIapInRelease(true);
            facts.setHasIapProductsSubmittedVerified(true);
            String code = "IOS_ASC_21B_UNSUBMITTED_IAP";
            StoreApiProbeVO store = new StoreApiProbeVO();
            store.setProvider(ComplianceEngineConstant.STORE_API_APPLE_ASC);
            store.setConnected(true);
            store.setIapQueryComplete(true);
            store.getIapProductStates().put("other", "MISSING_METADATA");
            checkScenario(snapshot, facts, store, code, CheckStatus.UNKNOWN);
            List<String> ids = List.of("current");
            facts.setReviewIapProductIds(ids);
            checkScenario(snapshot, facts, store, code, CheckStatus.UNKNOWN);
            store.getIapProductStates().put("current", "READY_TO_SUBMIT");
            checkScenario(snapshot, facts, store, code, CheckStatus.UNKNOWN);
            store.getIapProductStates().put("current", "APPROVED");
            checkScenario(snapshot, facts, store, code, CheckStatus.PASSED);
            store.setIapQueryComplete(false);
            checkScenario(snapshot, facts, store, code, CheckStatus.UNKNOWN);
            store.setErrorMessage("query failed");
            checkScenario(snapshot, facts, store, code, CheckStatus.ERROR);
            store.getIapProductStates().put("current", "MISSING_METADATA");
            checkScenario(snapshot, facts, store, code, CheckStatus.FAILED);
            Assertions.assertFalse(objectMapper.writeValueAsString(store).contains("other"));
        }
    }

    @Test
    void vitalsPreserveKnownBreachesButNeverPassAnIncompleteWindow() throws Exception {
        try (Connection connection = openH2WithComplianceSql()) {
            RuleEngineSnapshot snapshot = buildSnapshotFromDatabase(connection);
            ScanFacts facts = new ScanFacts();
            facts.setPlatform("android");
            String code = "ANDROID_PLAY_VITALS_BAD_BEHAVIOR";
            StoreApiProbeVO store = new StoreApiProbeVO();
            store.setProvider(ComplianceEngineConstant.STORE_API_GOOGLE_PLAY);
            store.setConnected(true);
            store.setUserPerceivedAnrRate(0.006);
            checkScenario(snapshot, facts, store, code, CheckStatus.UNKNOWN);
            store.setVitalsWindowEnd(LocalDate.of(2026, 12, 1));
            store.setErrorMessage("query failed");
            checkScenario(snapshot, facts, store, code, CheckStatus.FAILED);
            Assertions.assertEquals(CollectionStatus.PARTIAL, facts.getEvidence().status(EvidenceCode.STORE_VITALS));
            store.setUserPerceivedAnrRate(0.0);
            checkScenario(snapshot, facts, store, code, CheckStatus.ERROR);
            store.setErrorMessage(null);
            checkScenario(snapshot, facts, store, code, CheckStatus.UNKNOWN);
            store.setUserPerceivedCrashRate(0.0109);
            store.setUserPerceivedAnrRate(0.0047);
            checkScenario(snapshot, facts, store, code, CheckStatus.PASSED);
            store.setUserPerceivedAnrRate(null);
            store.setUserPerceivedCrashRate(0.011);
            checkScenario(snapshot, facts, store, code, CheckStatus.FAILED);
        }
    }

    private void checkScenario(RuleEngineSnapshot snapshot, ScanFacts facts, StoreApiProbeVO store,
            String code, CheckStatus expected) {
        SdkFingerprintMatcher.MatchResult match = matcher.match(facts.getPlatform(), facts.getRawDependencies(), snapshot);
        OnlineEvidence online = new OnlineEvidence(facts.getEvidence(), CURRENT_BUILD, null);
        online.addProbes(null, store);
        ComplianceRuleEngine.EvaluationResult result = ruleEngine.evaluate(facts, match.getDetectedSdks(), null, store, snapshot, "zh");
        assertCheck(result, code, expected);
    }

    private static final String BILLING_RULE = "ANDROID_PLAY_BILLING_LIBRARY_MIN_VERSION";
    private static final String GENERAL_RULE = "STORE_SDK_OUTDATED_VERSION";
    private static final String OLD_BILLING = "com.android.billingclient_billing:5.2.0";
    private static final String CURRENT_BILLING = "com.android.billingclient_billing:9.0.0";

    private ScanReportVO scanSummary(ComplianceScanService service, EvidenceInputDTO... evidence) {
        objectMapper.findAndRegisterModules();
        ScanRequestDTO request = new ScanRequestDTO();
        request.setEvidenceProtocolVersion(ComplianceEngineConstant.EVIDENCE_PROTOCOL_VERSION);
        request.setPlatform(ComplianceEngineConstant.PLATFORM_ANDROID);
        request.setAppIdentifier("org.demo.summary");
        request.setBuildIdentifier(CURRENT_BUILD);
        request.setAppVersion("2.0");
        List<EvidenceInputDTO> items = List.of(evidence);
        request.setEvidence(items);
        return service.scan(request, "zh");
    }

    /** 样本来自包内 META-INF 和模块标记，不得将下划线格式当作 Gradle 坐标。 */
    private EvidenceInputDTO dependencies(String location, String... dependencies) {
        JsonNode versions = objectMapper.valueToTree(dependencies);
        Instant now = Instant.now();
        return new EvidenceInputDTO(EvidenceCode.RAW_DEPENDENCIES, EvidenceSource.BINARY,
                EvidenceScope.APK, null, CollectionStatus.COMPLETE, versions, location, now, "test", CURRENT_BUILD, "2.0");
    }

    @Test
    void emptyEvidenceCannotProduceFullMarks() throws Exception {
        try (Connection conn = openH2WithComplianceSql()) {
            RuleEngineSnapshot snapshot = buildSnapshotFromDatabase(conn);
            ComplianceScanHistoryMapper mapper = Mockito.mock(ComplianceScanHistoryMapper.class);
            ComplianceScanService service = scanService(snapshot, mapper);
            ScanReportVO report = scanSummary(service);
            Assertions.assertEquals(0, report.getVerifiedRuleCount());
            Assertions.assertEquals(0, report.getCompletionRate().signum());
            Assertions.assertNull(report.getVerifiedComplianceRate());
            Assertions.assertTrue(report.getCriticalUnknownRuleCount() > 0);
            Assertions.assertEquals(0, report.getRemediationCount());
            Assertions.assertTrue(report.getPendingRuleCount() > 0);
        }
    }

    @Test
    void billingKeepsTwoRawRulesAndOneBlockingUpgradeInReportAndHistory() throws Exception {
        try (Connection conn = openH2WithComplianceSql()) {
            RuleEngineSnapshot snapshot = buildSnapshotFromDatabase(conn);
            ComplianceScanHistoryMapper mapper = Mockito.mock(ComplianceScanHistoryMapper.class);
            ComplianceScanService service = scanService(snapshot, mapper);
            EvidenceInputDTO versions = dependencies("app/META-INF", CURRENT_BILLING, OLD_BILLING, OLD_BILLING);
            ScanReportVO report = scanSummary(service, versions);
            Assertions.assertEquals(2, report.getStatusCounts().get(CheckStatus.FAILED));
            Assertions.assertEquals(1, report.getRemediationCount());
            Assertions.assertEquals(1, report.getBlockerCount());
            Assertions.assertEquals(0, report.getWarningCount());
            RemediationItemVO item = report.getRemediations().getFirst();
            Assertions.assertEquals(List.of(BILLING_RULE, GENERAL_RULE), item.ruleCodes());
            Assertions.assertEquals(List.of("5.2.0"), item.detectedVersions());
            Assertions.assertEquals("8.0.0", item.requiredVersion());
            Assertions.assertEquals("app/META-INF", item.sourceLocation());
            assertHistorySummary(mapper, report);
            EvidenceInputDTO upgrade = dependencies("app/META-INF", CURRENT_BILLING);
            ScanReportVO verified = scanSummary(service, upgrade);
            Assertions.assertTrue(verified.getVerifiedRemediations().get(item.key()).containsAll(item.ruleCodes()));
            EvidenceInputDTO different = dependencies("other/META-INF", CURRENT_BILLING);
            ScanReportVO moved = scanSummary(service, different);
            Assertions.assertFalse(moved.getVerifiedRemediations().containsKey(item.key()));
        }
    }

    private void assertHistorySummary(ComplianceScanHistoryMapper mapper, ScanReportVO report) {
        ArgumentCaptor<ComplianceScanHistoryEntity> captor = ArgumentCaptor.forClass(ComplianceScanHistoryEntity.class);
        Mockito.verify(mapper).insert(captor.capture());
        ComplianceScanHistoryEntity row = captor.getValue();
        Assertions.assertEquals(2, row.getFailedRuleCount());
        Assertions.assertEquals(1, row.getRemediationCount());
        Assertions.assertEquals(1, row.getBlockerCount());
        Assertions.assertEquals(report.getCompletionRate(), row.getCompletionRate());
        Assertions.assertEquals(report.getVerifiedComplianceRate(), row.getVerifiedComplianceRate());
        Assertions.assertEquals(report.getCriticalUnknownRuleCount(), row.getCriticalUnknownRuleCount());
        Assertions.assertTrue(row.getFailedRuleCodesJson().contains(GENERAL_RULE));
        Assertions.assertTrue(row.getFailedRuleCodesJson().contains(BILLING_RULE));
        Assertions.assertFalse(row.getEvidenceJson().contains(OLD_BILLING));
    }

    @Test
    void upgradeGroupsSeparateModulesAndOtherSdksButIgnorePreviousBuilds() throws Exception {
        try (Connection conn = openH2WithComplianceSql()) {
            RuleEngineSnapshot snapshot = buildSnapshotFromDatabase(conn);
            ComplianceScanHistoryMapper mapper = Mockito.mock(ComplianceScanHistoryMapper.class);
            ComplianceScanService service = scanService(snapshot, mapper);
            EvidenceInputDTO app = dependencies("app/META-INF", OLD_BILLING);
            EvidenceInputDTO feature = dependencies("feature/META-INF", OLD_BILLING);
            List<String> old = List.of(OLD_BILLING);
            EvidenceInputDTO otherBuild = observation(EvidenceCode.RAW_DEPENDENCIES, EvidenceSource.PROJECT_CONFIG,
                    CollectionStatus.COMPLETE, old, "other-build");
            ScanReportVO modules = scanSummary(service, app, feature, otherBuild);
            Assertions.assertEquals(2, modules.getRemediationCount());
            Assertions.assertEquals(2, modules.getBlockerCount());
            Assertions.assertNotEquals(modules.getRemediations().getFirst().key(), modules.getRemediations().getLast().key());
            EvidenceInputDTO multiple = dependencies("app/META-INF", OLD_BILLING, "google_admob:1.0.0");
            ScanReportVO twoSdks = scanSummary(service, multiple);
            List<RemediationItemVO> upgrades = twoSdks.getRemediations().stream().filter(i -> i.sdkCode() != null).toList();
            Assertions.assertEquals(2, upgrades.size());
            Assertions.assertEquals(List.of(BILLING_RULE, GENERAL_RULE), upgrades.getFirst().ruleCodes());
            Assertions.assertEquals(List.of(GENERAL_RULE), upgrades.getLast().ruleCodes());
        }
    }

    @Test
    void sameAnswerDoesNotMergeUnrelatedAdActions() throws Exception {
        try (Connection conn = openH2WithComplianceSql()) {
            RuleEngineSnapshot snapshot = buildSnapshotFromDatabase(conn);
            ComplianceScanHistoryMapper mapper = Mockito.mock(ComplianceScanHistoryMapper.class);
            ComplianceScanService service = scanService(snapshot, mapper);
            EvidenceInputDTO ads = dependencies("app/META-INF", "google_admob:99.0.0");
            EvidenceInputDTO answer = observation(EvidenceCode.HAS_AD_EXPERIENCE_POLICY_VERIFIED,
                    EvidenceSource.QUESTIONNAIRE, CollectionStatus.COMPLETE, false, CURRENT_BUILD);
            ScanReportVO report = scanSummary(service, ads, answer);
            Set<String> actions = new HashSet<>();
            for (RemediationItemVO item : report.getRemediations()) {
                if (item.ruleCodes().size() == 1) {
                    actions.add(item.ruleCodes().getFirst());
                }
            }
            Assertions.assertTrue(actions.contains("AD_INTERSTITIAL_UNEXPECTED_LAUNCH_POLICY"));
            Assertions.assertTrue(actions.contains("AD_REWARDED_VALUE_TRANSPARENCY"));
            Assertions.assertEquals(report.getRemediationCount(),
                    report.getBlockerCount() + report.getWarningCount() + report.getInfoCount());
        }
    }

    @Test
    void unknownVersionOrConflictCannotCloseOrCreateAnUpgrade() throws Exception {
        try (Connection conn = openH2WithComplianceSql()) {
            RuleEngineSnapshot snapshot = buildSnapshotFromDatabase(conn);
            ComplianceScanHistoryMapper mapper = Mockito.mock(ComplianceScanHistoryMapper.class);
            ComplianceScanService service = scanService(snapshot, mapper);
            EvidenceInputDTO old = dependencies("declared", OLD_BILLING);
            ScanReportVO first = scanSummary(service, old);
            String key = first.getRemediations().getFirst().key();
            EvidenceInputDTO missing = dependencies("declared", "com.android.billingclient_billing");
            ScanReportVO unknown = scanSummary(service, missing);
            Assertions.assertFalse(unknown.getVerifiedRemediations().containsKey(key));
            Assertions.assertTrue(unknown.getRemediations().isEmpty());
            EvidenceInputDTO different = dependencies("declared", CURRENT_BILLING);
            ScanReportVO conflict = scanSummary(service, old, different);
            Assertions.assertEquals(CollectionStatus.CONFLICT, conflict.getEvidenceStates().get(EvidenceCode.RAW_DEPENDENCIES));
            Assertions.assertFalse(conflict.getVerifiedRemediations().containsKey(key));
            Assertions.assertTrue(conflict.getRemediations().isEmpty());
        }
    }

    @Test
    void ratesUseRawStatusesAndExcludeManualAndInapplicable() {
        Map<CheckStatus, Integer> counts = new EnumMap<>(CheckStatus.class);
        for (CheckStatus status : CheckStatus.values()) {
            counts.put(status, 0);
        }
        counts.put(CheckStatus.MANUAL_REVIEW, 3);
        counts.put(CheckStatus.NOT_APPLICABLE, 9);
        ScanReportVO report = new ScanReportVO();
        report.setStatusCounts(counts);
        ScanSummary.fillRates(report);
        Assertions.assertNull(report.getCompletionRate());
        Assertions.assertNull(report.getVerifiedComplianceRate());
        Assertions.assertEquals(3, report.getPendingRuleCount());
        counts.put(CheckStatus.UNKNOWN, 1);
        counts.put(CheckStatus.ERROR, 1);
        counts.put(CheckStatus.PASSED, 2);
        counts.put(CheckStatus.FAILED, 1);
        ScanSummary.fillRates(report);
        Assertions.assertEquals(5, report.getAutomaticRuleCount());
        Assertions.assertEquals(3, report.getVerifiedRuleCount());
        Assertions.assertEquals(5, report.getPendingRuleCount());
        Assertions.assertEquals("60.00", report.getCompletionRate().toPlainString());
        Assertions.assertEquals("66.67", report.getVerifiedComplianceRate().toPlainString());
    }

    @Test
    void shouldSerializeSixCountsAndPersistOnlyConfirmedFailures() throws Exception {
        try (Connection conn = openH2WithComplianceSql()) {
            RuleEngineSnapshot snapshot = buildSnapshotFromDatabase(conn);
            ComplianceScanHistoryMapper historyMapper = Mockito.mock(ComplianceScanHistoryMapper.class);
            ComplianceScanService service = scanService(snapshot, historyMapper);
            ScanRequestDTO request = new ScanRequestDTO();
            request.setEvidenceProtocolVersion(ComplianceEngineConstant.EVIDENCE_PROTOCOL_VERSION);
            request.setPlatform("android");
            request.setAppIdentifier("org.demo.checks");
            request.setBuildIdentifier("build-33");
            JsonNode sdk = objectMapper.valueToTree(33);
            EvidenceInputDTO input = new EvidenceInputDTO(EvidenceCode.TARGET_SDK_VERSION, EvidenceSource.BINARY,
                    EvidenceScope.APK, null, CollectionStatus.COMPLETE, sdk, "AndroidManifest.xml", Instant.now(), "1.2", "build-33", null);
            List<EvidenceInputDTO> evidence = List.of(input);
            request.setEvidence(evidence);
            objectMapper.findAndRegisterModules();
            ScanReportVO report = service.scan(request, "zh");
            JsonNode json = objectMapper.findAndRegisterModules().valueToTree(report);
            Assertions.assertEquals(snapshot.getRules().size(), json.path("checks").size());
            Assertions.assertEquals(6, json.path("statusCounts").size());
            Assertions.assertEquals(1, json.path("statusCounts").path("FAILED").asInt());
            ArgumentCaptor<ComplianceScanHistoryEntity> captor = ArgumentCaptor.forClass(ComplianceScanHistoryEntity.class);
            Mockito.verify(historyMapper).insert(captor.capture());
            ComplianceScanHistoryEntity history = captor.getValue();
            Assertions.assertEquals(report.getStatusCounts().get(CheckStatus.UNKNOWN), history.getUnknownRuleCount());
            Assertions.assertEquals(report.getStatusCounts().get(CheckStatus.NOT_APPLICABLE), history.getNotApplicableRuleCount());
            Assertions.assertEquals("[\"" + TARGET_RULE + "\"]", history.getFailedRuleCodesJson());
            Assertions.assertEquals(report.getCompletionRate(), history.getCompletionRate());
            Assertions.assertEquals(report.getVerifiedComplianceRate(), history.getVerifiedComplianceRate());
            Assertions.assertEquals(1, history.getFailedRuleCount());
            Assertions.assertEquals(1, history.getRemediationCount());
            Assertions.assertEquals(report.getSnapshotHash(), history.getSnapshotHash());
            Assertions.assertEquals(report.getExecutorVersion(), history.getExecutorVersion());
            Assertions.assertTrue(history.getCheckStatusesJson().contains(TARGET_RULE));
            Assertions.assertEquals("build-33", history.getBuildIdentifier());
            Assertions.assertEquals(ComplianceEngineConstant.EVIDENCE_PROTOCOL_VERSION, report.getEvidenceProtocolVersion());
            Assertions.assertEquals(report.getEvidenceProtocolVersion(), history.getEvidenceProtocolVersion());
            JsonNode archive = objectMapper.readTree(history.getEvidenceJson());
            Assertions.assertEquals(report.getEvidenceProtocolVersion(), archive.get("evidenceProtocolVersion").asText());
            Assertions.assertEquals("APK", archive.at("/observations/0/collectionScope").asText());
            Assertions.assertTrue(history.getEvidenceJson().contains("targetSdkVersion"));
            Assertions.assertEquals("build-33", json.path("buildIdentifier").asText());
            Assertions.assertEquals("COMPLETE", json.path("evidenceStates").path("targetSdkVersion").asText());
        }
    }

    private ComplianceScanService scanService(RuleEngineSnapshot snapshot, ComplianceScanHistoryMapper history) {
        RuleEngineSnapshotManager manager = Mockito.mock(RuleEngineSnapshotManager.class);
        Mockito.when(manager.getSnapshot()).thenReturn(snapshot);
        ComplianceProbeProperties properties = new ComplianceProbeProperties();
        DomainComplianceProber prober = new DomainComplianceProber(properties);
        StoreApiProbeService store = new StoreApiProbeService(properties, objectMapper);
        ComplianceUnknownSdkStatMapper stats = Mockito.mock(ComplianceUnknownSdkStatMapper.class);
        Mockito.when(history.insert(Mockito.any(ComplianceScanHistoryEntity.class))).thenReturn(1);
        return new ComplianceScanService(manager, matcher, prober, store, ruleEngine, artifactGenerator,
                stats, history, objectMapper);
    }

    /** 每个注册类型固定一条目录样本，独立执行，避免目录顺序或路由错误掩盖漏测。 */
    @TestFactory
    List<DynamicTest> evaluateRegisteredTypesIndependently() throws Exception {
        RuleEngineSnapshot snapshot;
        try (Connection conn = openH2WithComplianceSql()) {
            snapshot = buildSnapshotFromDatabase(conn);
        }
        Set<String> remaining = new HashSet<>(registry.getRegisteredTypes());
        List<DynamicTest> tests = new ArrayList<>();
        Map<String, CheckReason> expectations = getExpectedReasonMap();
        for (RuleDefinitionModel rule : snapshot.getRules()) {
            CheckReason expected = expectations.get(rule.getRuleCode());
            if (expected == null) {
                continue;
            }
            String type = rule.getEvaluatorType();
            Assertions.assertTrue(remaining.remove(type), type);
            DynamicTest test = DynamicTest.dynamicTest(type, () -> assertDecision(rule, snapshot, expected));
            tests.add(test);
        }
        Assertions.assertTrue(remaining.isEmpty(), "缺少独立样本的评估器 " + remaining);
        Assertions.assertEquals(expectations.size(), tests.size());
        return tests;
    }

    private void assertDecision(RuleDefinitionModel rule, RuleEngineSnapshot snapshot, CheckReason expected) {
        RuleContext context = createEvaluationContext(rule, snapshot);
        Assertions.assertTrue(RulePrerequisites.check(context).isEmpty(), rule.getRuleCode());
        RuleEvaluator evaluator = registry.require(rule.getEvaluatorType());
        RuleDecision decision = evaluator.evaluate(context);
        Assertions.assertEquals(expected, decision.reason(), rule.getRuleCode());
        Assertions.assertEquals(expected.getStatus(), decision.status());
        Assertions.assertFalse(decision.reason().description("zh").isBlank());
        Assertions.assertFalse(decision.reason().description("en").isBlank());
        Assertions.assertFalse(decision.evidenceCodes().isEmpty());
        Assertions.assertEquals(context.evidenceCodes(), decision.evidenceCodes());
    }

    /** 样本只提交列出的事实。未提供的技术字段必须保持证据不足。 */
    private Map<String, CheckReason> getExpectedReasonMap() {
        Map<String, CheckReason> reasons = new HashMap<>();
        List<String> verified = List.of("STORE_IOS_PRIVACY_MANIFEST_MISSING", TARGET_RULE, "IOS_GUIDELINE_54_VPN_ORG_POLICY",
                "STORE_SDK_OUTDATED_VERSION", "ANDROID_DEBUGGABLE_ENABLED", "ANDROID_MISSING_64BIT_ABI",
                "PERM_ANDROID_QUERY_ALL_PACKAGES", "PERM_ANDROID_AD_ID_CONFLICT", "IOS_PERMISSION_DESCRIPTION_QUALITY",
                "IOS_BACKGROUND_MODES_AUDIT", "STORE_IOS_MIN_SDK_VERSION", POLICY_RULE, "STORE_METADATA_PROHIBITED_TERMS",
                "AD_FAMILIES_CERTIFIED_WHITELIST", "AD_ATTRIBUTIONKIT_PRIVACY_SANDBOX", "IOS_LOCAL_NETWORK_BONJOUR_CHECK",
                "ANDROID_FGS_TYPE_MISMATCH", "STORE_IOS_MIN_OS_VERSION", "GOOGLE_PROMINENT_DISCLOSURE_REQUIRED",
                "PRIVACY_POLICY_SDK_CONSISTENCY", "PERM_ANDROID_POST_NOTIFICATIONS_MISSING", "ANDROID_AAB_BASE_SIZE_200MB",
                "STORE_METADATA_TRADEMARK_IMPERSONATION", "STORE_METADATA_PROMOTIONAL_SPAM", "STORE_DDA_114_ENTITY_CONSISTENCY",
                "AD_COPY_POLICY_VIOLATION", "IOS_ASC_21B_UNSUBMITTED_IAP");
        List<String> violations = List.of("PRIVACY_US_CCPA_META_LDU",
                "AD_APP_ADS_TXT_CROSS_CHECK", "AD_IOS_ATT_AND_SKAN_MISSING", "STORE_IOS_REQUIRED_REASON_API_MISSING",
                "STORE_DEEP_LINK_WELL_KNOWN_CHECK", "PAY_REGIONAL_EXTERNAL_BILLING_RULES", "AD_LANDING_PAGE_COMPLIANCE",
                "IOS_GUIDELINE_15_SUPPORT_URL_PROBE");
        List<String> missing = List.of("SEC_HARDCODED_SECRET_LEAK", "SEC_ANDROID_EXPORTED_COMPONENT",
                "SEC_DEBUG_SIGN_OR_DEV_ENDPOINT", "SEC_ANDROID_16KB_ELF_UNALIGNED", "STORE_DEEPLINK_SCHEME_AUDIT",
                "AD_NON_ADMOB_TEST_MODE_RESIDUAL", "IOS_SDK_CODE_SIGNATURE_MISSING", "ANDROID_EDGE_TO_EDGE_LARGE_SCREEN",
                "ANDROID_SAFETYNET_DEPRECATED_PLAY_INTEGRITY", "IOS_PRIVATE_API_ITMS_90338", "STORE_TEMPLATE_SPAM_43",
                "SEC_GOOGLE_ASI_VULNERABILITY", "ANDROID_PLAY_ORG_ACCOUNT_REQUIRED", "IOS_ITMS_90683_MISSING_PURPOSE_STRING",
                "PAY_PCI_DSS_V4_TRANSPORT_SECURITY", "IOS_UIWEBVIEW_REMNANT");
        addExpectations(reasons, verified, CheckReason.VERIFIED);
        addExpectations(reasons, violations, CheckReason.VIOLATION);
        addExpectations(reasons, missing, CheckReason.INPUT);
        reasons.put("INDUSTRY_SPECIAL_VERTICAL_COMPLIANCE", CheckReason.QUESTION);
        return reasons;
    }

    private void addExpectations(Map<String, CheckReason> reasons, List<String> codes, CheckReason reason) {
        for (String code : codes) {
            Assertions.assertNull(reasons.put(code, reason), code);
        }
    }

    /** 用目录中的实际规则、固定应用事实和离线探测结果构建单条判断输入。 */
    private RuleContext createEvaluationContext(RuleDefinitionModel rule, RuleEngineSnapshot snapshot) {
        ScanFacts facts = createEvaluationFacts(rule);
        DetectedSdkVO social = createDetectedSdk("facebook_login", ComplianceEngineConstant.CATEGORY_SOCIAL_LOGIN);
        DetectedSdkVO ads = createDetectedSdk("google_admob", ComplianceEngineConstant.CATEGORY_AD_NETWORK);
        ads.setAppAdsTxtDomain("example.org");
        DetectedSdkVO payment = createDetectedSdk("stripe_sdk", ComplianceEngineConstant.CATEGORY_THIRD_PARTY_PAYMENT);
        List<DetectedSdkVO> sdks = List.of(social, ads, payment);
        StoreApiProbeVO store = new StoreApiProbeVO();
        store.setProvider(ComplianceEngineConstant.STORE_API_APPLE_ASC);
        store.setConnected(true);
        store.setIapQueryComplete(true);
        store.getIapProductStates().put("current", "APPROVED");
        facts.setHasIapInRelease(true);
        List<String> products = List.of("current");
        facts.setReviewIapProductIds(products);
        facts.setHasIapProductsSubmittedVerified(true);
        AppAdsTxtProbeVO probe = createWebProbe(facts);
        Set<EvidenceCode> fields = RuleEvidence.resolveCodes(rule, facts);
        return new RuleContext(rule, facts, sdks, probe, store, snapshot, fields);
    }

    private DetectedSdkVO createDetectedSdk(String code, String category) {
        DetectedSdkVO sdk = new DetectedSdkVO();
        sdk.setSdkCode(code);
        sdk.setSdkName(code);
        sdk.setSdkCategory(category);
        sdk.setVersionCompliant(true);
        return sdk;
    }

    private ScanFacts createEvaluationFacts(RuleDefinitionModel rule) {
        ScanFacts facts = new ScanFacts();
        String platform = ComplianceEngineConstant.PLATFORM_IOS.equals(rule.getPlatform())
                ? ComplianceEngineConstant.PLATFORM_IOS : ComplianceEngineConstant.PLATFORM_ANDROID;
        facts.setPlatform(platform);
        facts.setAppIdentifier("org.demo.evaluator");
        List<String> markets = List.of("US", "EEA");
        facts.setTargetMarkets(markets);
        facts.setBusinessGoodsType(ComplianceEngineConstant.GOODS_DIGITAL);
        List<String> dependencies = List.of("facebook_login", "google_admob", "stripe_sdk");
        facts.setRawDependencies(dependencies);
        facts.setStoreTitle("Sample");
        facts.setAdCopyText("Sample");
        facts.setStoreDescriptionText("Sample description");
        facts.setTargetsChildrenUnder13(true);
        facts.setHasProminentDisclosure(true);
        facts.setMetaLduEnabled(false);
        facts.setHasGoogleExternalBillingDeclared(false);
        populatePlatformFacts(facts);
        return facts;
    }

    private void populatePlatformFacts(ScanFacts facts) {
        List<String> empty = List.of();
        Map<String, String> keys = Map.of();
        List<String> abis = List.of("arm64-v8a");
        facts.setTargetSdkVersion(36);
        facts.setIosBuildSdkVersion("26.0");
        facts.setIosMinimumOsVersion("15.0");
        facts.setPermissions(empty);
        facts.setDebuggable(false);
        facts.setEntitlements(empty);
        facts.setHasPrivacyManifest(true);
        facts.setManifestKeys(keys);
        facts.setSkadnetworkIds(empty);
        facts.setDeclaredRequiredReasonApis(empty);
        facts.setDetectedRequiredReasonApis(empty);
        facts.setBackgroundModes(empty);
        facts.setQuerySchemes(empty);
        facts.setBonjourServices(empty);
        facts.setNativeAbis(abis);
        facts.setForegroundServiceTypes(empty);
        facts.setHasServiceMissingFgsType(false);
        facts.setBaseModuleDownloadBytes(1024L);
    }

    private AppAdsTxtProbeVO createWebProbe(ScanFacts facts) {
        facts.setPrivacyPolicyUrl("https://example.org/privacy");
        facts.setDeveloperDomain("example.org");
        facts.setDeveloperEntityName("Example");
        facts.setSupportUrl("https://example.org/support");
        facts.setAdLandingPageUrl("https://example.org/ad");
        facts.setCheckDeepLinks(true);
        AppAdsTxtProbeVO probe = new AppAdsTxtProbeVO();
        probe.setPrivacyPolicyHttpStatus(200);
        probe.setPrivacyPolicyReachable(true);
        probe.setPrivacyPolicyTextAvailable(true);
        probe.setSupportUrlHttpStatus(404);
        probe.setAdLandingPageHttpStatus(404);
        probe.setAppAdsTxtHttpStatus(404);
        probe.setDeepLinkHttpStatus(404);
        return probe;
    }

    @Test
    void shouldLoadAllSqlCatalogAndValidateEveryRuleEvaluatorAndFlagField() throws Exception {
        try (Connection conn = openH2WithComplianceSql()) {
            RuleEngineSnapshot snapshot = buildSnapshotFromDatabase(conn);

            Assertions.assertTrue(snapshot.getSdks().size() >= 84, "SDK 目录应至少包含 84 个");
            Assertions.assertTrue(snapshot.getCategories().size() >= 5, "场景分类治理表应至少包含 5 个分类");
            Assertions.assertTrue(snapshot.getRules().size() >= 223, "规则定义应至少包含 223 条纯出海规则");
            Assertions.assertTrue(snapshot.getTrademarks().size() >= 50, "商标风控目录应至少包含 50 个海外高危品牌");

            Set<String> validCategoryCodes = new HashSet<String>();
            for (RuleCategoryModel cat : snapshot.getCategories()) {
                validCategoryCodes.add(cat.getCategoryCode());
            }

            Set<String> supportedEvaluators = registry.getRegisteredTypes();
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
                Set<EvidenceCode> dependencies = RuleEvidence.resolveCodes(rule, rule.getPlatform());
                Assertions.assertFalse(dependencies.isEmpty(), rule.getRuleCode());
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
        ScanFacts iosReq = new ScanFacts();
        iosReq.setPlatform(ComplianceEngineConstant.PLATFORM_IOS);
        iosReq.setAppIdentifier("com.demo.real.ios");
        iosReq.setTargetMarkets(Arrays.asList("US", "EEA"));
        iosReq.setBusinessGoodsType(ComplianceEngineConstant.GOODS_DIGITAL);
        iosReq.setHasPrivacyManifest(Boolean.FALSE);
        iosReq.setEntitlements(Collections.emptyList());
        iosReq.setRawDependencies(Arrays.asList("google_admob:11.0.0", "StripePaymentSheet:23.0.0"));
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

        ScanFacts androidReq = new ScanFacts();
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
        ScanFacts usNormal = new ScanFacts();
        usNormal.setPlatform(ComplianceEngineConstant.PLATFORM_IOS);
        usNormal.setAppIdentifier("com.demo.usnormal");
        usNormal.setTargetMarkets(Collections.singletonList("US"));
        usNormal.setSupportsAccountCreation(Boolean.TRUE);
        usNormal.setHasWaMhmdaCompliance(Boolean.FALSE);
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
        ScanFacts androidExtPay = new ScanFacts();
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
        ScanFacts fgsMismatch = new ScanFacts();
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
        ScanFacts iosBinaryCheck = new ScanFacts();
        iosBinaryCheck.setPlatform(ComplianceEngineConstant.PLATFORM_IOS);
        iosBinaryCheck.setAppIdentifier("com.demo.iosbin");
        iosBinaryCheck.setHasPrivacyManifest(Boolean.TRUE);
        iosBinaryCheck.setDeclaredRequiredReasonApis(Collections.emptyList());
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
        ScanFacts androidCallLog = new ScanFacts();
        androidCallLog.setPlatform(ComplianceEngineConstant.PLATFORM_ANDROID);
        androidCallLog.setAppIdentifier("com.demo.calllog");
        androidCallLog.setPermissions(Collections.singletonList("android.permission.WRITE_CALL_LOG"));
        androidCallLog.setSkipDomainProbe(Boolean.TRUE);
        ComplianceRuleEngine.EvaluationResult callLogEval =
                ruleEngine.evaluate(androidCallLog, Collections.emptyList(), null, snapshot, "zh");
        List<String> callLogCodes = callLogEval.getFindings().stream().map(ComplianceFindingVO::getRuleCode).toList();
        Assertions.assertTrue(callLogCodes.contains("PERM_ANDROID_SMS_CALL_LOG"));

        // 8. Adyen 三方支付识别 + PCI-DSS v4.0.1 明文传输 BLOCKER + EEA 3DS2/SCA 提醒
        ScanFacts adyenReq = new ScanFacts();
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
        ScanFacts chAdReq = new ScanFacts();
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
        ScanFacts oneUiPack = new ScanFacts();
        oneUiPack.setPlatform(ComplianceEngineConstant.PLATFORM_ANDROID);
        oneUiPack.setAppIdentifier("com.indie.minimal.icons");
        oneUiPack.setStoreTitle("Minimal Icon Pack");
        oneUiPack.setStoreDescriptionText("Bring fresh One UI icon pack style to your home screen.");
        oneUiPack.setSkipDomainProbe(Boolean.TRUE);
        ComplianceRuleEngine.EvaluationResult oneUiEval =
                ruleEngine.evaluate(oneUiPack, Collections.emptyList(), null, snapshot, "zh");
        List<String> oneUiCodes = oneUiEval.getFindings().stream().map(ComplianceFindingVO::getRuleCode).toList();
        Assertions.assertTrue(oneUiCodes.contains("STORE_METADATA_TRADEMARK_IMPERSONATION"));

        ScanFacts safeCompat = new ScanFacts();
        safeCompat.setPlatform(ComplianceEngineConstant.PLATFORM_ANDROID);
        safeCompat.setAppIdentifier("com.indie.clean.icons");
        safeCompat.setStoreTitle("Clean Vector Icons");
        safeCompat.setStoreDescriptionText("High pixel density vector icons compatible with Samsung devices.");
        safeCompat.setSkipDomainProbe(Boolean.TRUE);
        ComplianceRuleEngine.EvaluationResult safeEval =
                ruleEngine.evaluate(safeCompat, Collections.emptyList(), null, snapshot, "zh");
        List<String> safeCodes = safeEval.getFindings().stream().map(ComplianceFindingVO::getRuleCode).toList();
        Assertions.assertFalse(safeCodes.contains("STORE_METADATA_TRADEMARK_IMPERSONATION"));

        ScanFacts promoTitle = new ScanFacts();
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
        ScanFacts adAntiPatternReq = new ScanFacts();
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
        mockProbe.setPrivacyPolicyTextAvailable(true);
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
        ScanFacts iosReq = new ScanFacts();
        iosReq.setPlatform(ComplianceEngineConstant.PLATFORM_IOS);
        iosReq.setAppIdentifier("com.demo.ios.gap");
        iosReq.setStoreTitle("Demo Beta App");
        iosReq.setStoreDescriptionText("Coming soon! Measure blood pressure with your phone camera.");
        iosReq.setSupportUrl("https://support.example.com/help");
        iosReq.setHasSubscriptionModel(Boolean.TRUE);
        iosReq.setHasIapInRelease(true);
        iosReq.setHasIapProductsSubmittedVerified(Boolean.FALSE);
        iosReq.setRequiresPushNotificationToUse(Boolean.TRUE);
        iosReq.setBlocksAppWhenPermissionDenied(Boolean.TRUE);
        iosReq.setDeclaresIpadSupport(Boolean.TRUE);
        iosReq.setHasIpadLayoutVerified(Boolean.FALSE);
        iosReq.setHasIncentivizedReviewOrDeceptiveAds(Boolean.TRUE);
        iosReq.setRawDependencies(Collections.singletonList("google_admob:12.0.0"));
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
        ScanFacts androidReq = new ScanFacts();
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

        // 4 条全自动补齐规则回归（Families Google Sign-In、流媒体下载器、iOS VPN Entitlement、博彩抽奖词）
        ScanFacts autoIos = new ScanFacts();
        autoIos.setPlatform(ComplianceEngineConstant.PLATFORM_IOS);
        autoIos.setAppIdentifier("com.demo.auto.ios");
        autoIos.setStoreTitle("Fast YouTube Downloader");
        autoIos.setStoreDescriptionText("Win cash prize in our daily sweepstakes!");
        autoIos.setEntitlements(Collections.singletonList("com.apple.developer.networking.vpn.api"));
        autoIos.setSkipDomainProbe(Boolean.TRUE);
        ComplianceRuleEngine.EvaluationResult autoIosEval =
                ruleEngine.evaluate(autoIos, Collections.emptyList(), null, snapshot, "zh");
        List<String> autoIosCodes = autoIosEval.getFindings().stream().map(ComplianceFindingVO::getRuleCode).toList();
        Assertions.assertTrue(autoIosCodes.contains("STORE_MEDIA_DOWNLOADER_COPYRIGHT"));
        Assertions.assertTrue(autoIosCodes.contains("IOS_GUIDELINE_54_VPN_ORG_POLICY"));
        Assertions.assertTrue(autoIosCodes.contains("STORE_GAMBLING_SWEEPSTAKES_KEYWORDS"));

        ScanFacts autoKids = new ScanFacts();
        autoKids.setPlatform(ComplianceEngineConstant.PLATFORM_ANDROID);
        autoKids.setAppIdentifier("com.demo.kids.game");
        autoKids.setTargetsChildrenUnder13(Boolean.TRUE);
        autoKids.setRawDependencies(Collections.singletonList("com.google.android.gms_play-services-auth:21.0.0"));
        autoKids.setSkipDomainProbe(Boolean.TRUE);
        SdkFingerprintMatcher.MatchResult kidsMatch =
                matcher.match(autoKids.getPlatform(), autoKids.getRawDependencies(), snapshot);
        ComplianceRuleEngine.EvaluationResult kidsEval =
                ruleEngine.evaluate(autoKids, kidsMatch.getDetectedSdks(), null, snapshot, "zh");
        List<String> kidsCodes = kidsEval.getFindings().stream().map(ComplianceFindingVO::getRuleCode).toList();
        Assertions.assertTrue(kidsCodes.contains("ANDROID_FAMILIES_GOOGLE_SIGNIN_CONFLICT"));

        // 商店只读 API 实时探测规则回归（Apple 2.1(b) 未提审 IAP & Google Android Vitals 崩溃红线）
        StoreApiProbeVO appleLive = new StoreApiProbeVO();
        appleLive.setConnected(true);
        appleLive.setProvider(ComplianceEngineConstant.STORE_API_APPLE_ASC);
        appleLive.getIapProductStates().put("com.demo.lifetime", "MISSING_METADATA");
        autoIos.setHasIapInRelease(true);
        List<String> products = List.of("com.demo.lifetime");
        autoIos.setReviewIapProductIds(products);
        ComplianceRuleEngine.EvaluationResult ascEval =
                ruleEngine.evaluate(autoIos, Collections.emptyList(), null, appleLive, snapshot, "zh");
        List<String> ascCodes = ascEval.getFindings().stream().map(ComplianceFindingVO::getRuleCode).toList();
        Assertions.assertTrue(ascCodes.contains("IOS_ASC_21B_UNSUBMITTED_IAP"));

        StoreApiProbeVO googleLive = new StoreApiProbeVO();
        googleLive.setConnected(true);
        googleLive.setProvider(ComplianceEngineConstant.STORE_API_GOOGLE_PLAY);
        googleLive.setVitalsWindowEnd(LocalDate.of(2026, 12, 10));
        googleLive.setUserPerceivedCrashRate(0.0185D);
        googleLive.setUserPerceivedAnrRate(0.0062D);
        ComplianceRuleEngine.EvaluationResult vitalsEval =
                ruleEngine.evaluate(autoKids, Collections.emptyList(), null, googleLive, snapshot, "zh");
        List<String> vitalsCodes = vitalsEval.getFindings().stream().map(ComplianceFindingVO::getRuleCode).toList();
        Assertions.assertTrue(vitalsCodes.contains("ANDROID_PLAY_VITALS_BAD_BEHAVIOR"));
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
        ScanFacts probeDto = new ScanFacts();
        Field dtoField = findDtoField(fieldName);
        if (dtoField == null) {
            return false;
        }
        dtoField.setAccessible(true);
        dtoField.set(probeDto, Boolean.TRUE);
        return Boolean.TRUE.equals(RuleConditions.readBooleanFlag(probeDto, fieldName));
    }

    private Field findDtoField(String fieldName) {
        try {
            return ScanFacts.class.getDeclaredField(fieldName);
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

    Connection openH2WithComplianceSql() throws Exception {
        String url = "jdbc:h2:mem:compliance_catalog_test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE";
        Connection conn = DriverManager.getConnection(url, "sa", "");
        executePostgresScriptInH2(conn, "sql/compliance.sql");
        executePostgresScriptInH2(conn, "sql/compliance_data.sql");
        return conn;
    }

    private void executePostgresScriptInH2(Connection conn, String resourcePath) throws Exception {
        String rawSql = readClasspathResource(resourcePath);
        // H2 仅运行工作目录回归。聚合视图、不可变约束及发布事务由 PostgreSQL 验证。
        String adapted = rawSql.split("-- PostgreSQL ", 2)[0]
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

    RuleEngineSnapshot buildSnapshotFromDatabase(Connection conn) throws Exception {
        List<SdkCatalogModel> sdks = loadSdks(conn);
        Map<String, SdkCatalogModel> sdkByCode = new LinkedHashMap<String, SdkCatalogModel>(sdks.size());
        for (SdkCatalogModel sdk : sdks) {
            sdkByCode.put(sdk.getSdkCode(), sdk);
        }
        List<RuleCategoryModel> categories = loadCategories(conn);
        List<RuleDefinitionModel> rules = loadRules(conn);
        Map<Long, Map<String, RuleI18nModel>> i18nMap = loadI18n(conn);
        List<TrademarkCatalogModel> trademarks = loadTrademarks(conn);
        PolicyLibrary policies = PolicyLibraryTest.loadPolicies(conn);
        AppleSdkList appleList = loadAppleList(conn);
        return new RuleEngineSnapshot("sql-test", "test-digest", "test-executor", Instant.now(), sdks, sdkByCode, categories, rules, i18nMap,
                trademarks, policies, appleList);
    }

    private AppleSdkList loadAppleList(Connection conn) throws Exception {
        String header = "select * from compliance_sdk_apple_list where data_status=1 and del_flag=0";
        String items = "select * from compliance_sdk_apple_entry where edition=? and data_status=1 and del_flag=0 order by id";
        try (Statement stmt = conn.createStatement(); ResultSet rs = stmt.executeQuery(header);
                PreparedStatement ps = conn.prepareStatement(items)) {
            Assertions.assertTrue(rs.next());
            String edition = rs.getString("edition");
            ps.setString(1, edition);
            List<AppleSdkList.Entry> entries = new ArrayList<>();
            try (ResultSet rows = ps.executeQuery()) {
                while (rows.next()) {
                    AppleSdkList.Entry entry = new AppleSdkList.Entry(rows.getString("official_name"),
                            rows.getString("identifier"), rows.getString("sdk_code"));
                    entries.add(entry);
                }
            }
            Instant verified = rs.getTimestamp("verified_at").toInstant();
            return new AppleSdkList(rs.getLong("id"), edition, rs.getInt("expected_count"),
                    rs.getString("source_url"), verified, entries);
        }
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

    /** H2 不具备 PostgreSQL 的 jsonb_agg，按相同的业务列投影模块与各明细表。 */
    private List<SdkCatalogModel> loadSdks(Connection conn) throws Exception {
        String sql = """
                select m.id, m.sdk_code, m.sdk_name, m.sdk_category, m.sort, m.product_code,
                       p.product_name, p.vendor, p.website
                from compliance_sdk_module m
                join compliance_sdk_catalog p on p.product_code = m.product_code
                where m.data_status = 1 and m.del_flag = 0 and p.data_status = 1 and p.del_flag = 0
                order by m.sort, m.id
                """;
        objectMapper.findAndRegisterModules();
        Map<String, ObjectNode> rows = new LinkedHashMap<>();
        try (Statement stmt = conn.createStatement(); ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                ObjectNode row = sdkRow(rs);
                rows.put(rs.getString("sdk_code"), row);
            }
        }
        loadDetails(conn, rows, "fingerprint", "fingerprints");
        loadDetails(conn, rows, "version_rule", "versionRules");
        loadDetails(conn, rows, "source", "sources");
        loadDetails(conn, rows, "policy", "policies");
        loadDetails(conn, rows, "dependency", "dependencies");
        loadDetails(conn, rows, "data_practice", "practices");
        List<SdkCatalogModel> modules = new ArrayList<>();
        for (ObjectNode row : rows.values()) {
            SdkCatalogModel module = objectMapper.treeToValue(row, SdkCatalogModel.class);
            modules.add(module);
        }
        return modules;
    }

    private void loadDetails(Connection conn, Map<String, ObjectNode> modules, String table, String field) throws Exception {
        for (ObjectNode module : modules.values()) {
            module.putArray(field);
        }
        String sql = "select * from compliance_sdk_" + table + " where data_status = 1 and del_flag = 0 order by id";
        try (Statement stmt = conn.createStatement(); ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                ObjectNode item = sdkRow(rs);
                ObjectNode module = modules.get(rs.getString("sdk_code"));
                item.remove("id");
                item.remove("sdkCode");
                module.withArray(field).add(item);
            }
        }
    }

    private ObjectNode sdkRow(ResultSet rs) throws Exception {
        ObjectNode row = objectMapper.createObjectNode();
        Set<String> audit = Set.of("create_time", "create_by", "update_time", "update_by", "version", "del_flag", "data_status");
        for (int i = 1; i <= rs.getMetaData().getColumnCount(); i++) {
            String key = rs.getMetaData().getColumnName(i).toLowerCase(Locale.ROOT);
            if (audit.contains(key)) {
                continue;
            }
            StringBuilder name = new StringBuilder();
            for (String part : key.split("_")) {
                name.append(name.isEmpty() ? part : Character.toUpperCase(part.charAt(0)) + part.substring(1));
            }
            JsonNode value = switch (key) {
                case "purposes", "reason_codes" -> objectMapper.readTree(rs.getString(i));
                case "verified_at" -> objectMapper.valueToTree(rs.getTimestamp(i).toInstant());
                case "effective_from", "effective_until" -> objectMapper.valueToTree(rs.getString(i));
                default -> objectMapper.valueToTree(rs.getObject(i));
            };
            row.set(name.toString(), value);
        }
        return row;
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
