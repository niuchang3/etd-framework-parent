package org.etd.compliance.engine.core;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.InputStream;
import java.sql.Connection;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.etd.compliance.engine.constant.CheckStatus;
import org.etd.compliance.engine.constant.CollectionStatus;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.constant.EvidenceCode;
import org.etd.compliance.engine.constant.EvidenceScope;
import org.etd.compliance.engine.controller.dto.EvidenceInputDTO;
import org.etd.compliance.engine.controller.dto.ScanRequestDTO;
import org.etd.compliance.engine.controller.vo.AppAdsTxtProbeVO;
import org.etd.compliance.engine.controller.vo.ComplianceFindingVO;
import org.etd.compliance.engine.controller.vo.StoreApiProbeVO;
import org.etd.compliance.engine.model.RuleDefinitionModel;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.model.ScanFacts;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/** 固定输入和预期独立于 SQL。缺证据时仅移除目标值，保留适用条件。 */
class RuleScenarioTest {
    private static final String BUILD = "release";
    private static final String MISSING = "missing";
    private static final String OUTSIDE = "outside";
    private static final String FAILURE = "collectionFailure";
    private final ObjectMapper mapper = new ObjectMapper();
    private final SdkFingerprintMatcher matcher = new SdkFingerprintMatcher();
    private final RuleEvaluatorRegistry registry = new RuleEvaluatorRegistry();
    private final ComplianceRuleEngine engine = new ComplianceRuleEngine(registry);
    private RuleEngineSnapshot snapshot;

    @TestFactory
    List<DynamicTest> checkEveryEnabledRule() throws Exception {
        ComplianceSqlCatalogConsistencyTest catalog = new ComplianceSqlCatalogConsistencyTest();
        Set<String> pending = new HashSet<>();
        List<DynamicTest> tests = new ArrayList<>();
        try (Connection connection = catalog.openH2WithComplianceSql();
                InputStream input = getClass().getResourceAsStream("/rule-scenarios.json")) {
            snapshot = catalog.buildSnapshotFromDatabase(connection);
            for (RuleDefinitionModel rule : snapshot.getRules()) {
                Assertions.assertTrue(pending.add(rule.getRuleCode()));
            }
            for (JsonNode row : mapper.readTree(input)) {
                String code = row.required("rule").asText();
                Assertions.assertTrue(pending.remove(code), "重复或已停用 " + code);
                CheckStatus normal = status(row, "normalStatus", CheckStatus.PASSED);
                CheckStatus risk = status(row, "riskStatus", CheckStatus.FAILED);
                Assertions.assertTrue(normal == CheckStatus.PASSED || normal == CheckStatus.NOT_APPLICABLE, code);
                Assertions.assertTrue(risk == CheckStatus.FAILED || risk == CheckStatus.MANUAL_REVIEW, code);
                tests.add(scenario(row, "normal", normal));
                tests.add(scenario(row, "risk", risk));
                tests.add(scenario(row, MISSING, CheckStatus.UNKNOWN));
                Assertions.assertNotEquals(row.has(OUTSIDE), row.has(FAILURE), code);
                tests.add(row.has(OUTSIDE) ? scenario(row, OUTSIDE, CheckStatus.NOT_APPLICABLE)
                        : scenario(row, FAILURE, CheckStatus.ERROR));
            }
        }
        Assertions.assertTrue(pending.isEmpty(), "缺少回归样例 " + pending);
        return tests;
    }

    private CheckStatus status(JsonNode row, String key, CheckStatus fallback) {
        String value = row.path(key).asText(fallback.getCode());
        for (CheckStatus status : CheckStatus.values()) {
            if (status.getCode().equals(value)) {
                return status;
            }
        }
        throw new IllegalArgumentException(value);
    }

    private DynamicTest scenario(JsonNode row, String slot, CheckStatus expected) {
        String name = row.required("rule").asText() + " / " + slot + " -> " + expected;
        return DynamicTest.dynamicTest(name, () -> verify(row, slot, expected));
    }

    private void verify(JsonNode row, String slot, CheckStatus expected) throws Exception {
        String code = row.required("rule").asText();
        EvidenceCode anchor = EvidenceCode.fromCode(row.required("evidence").asText());
        ObjectNode values = inputs(row, slot);
        String platform = values.path("platform").asText(row.required("platform").asText());
        values.remove("platform");
        StoreApiProbeVO store = store(values);
        AppAdsTxtProbeVO web = mapper.treeToValue(values.remove("web"), AppAdsTxtProbeVO.class);
        ScanFacts facts = facts(platform, values);
        OnlineEvidence online = new OnlineEvidence(facts.getEvidence(), BUILD, null);
        online.addProbes(web, store);
        if (FAILURE.equals(slot)) {
            facts.getEvidence().resolve(anchor, CollectionStatus.COLLECTION_FAILED);
        }
        SdkFingerprintMatcher.MatchResult match = matcher.match(platform, facts.getRawDependencies(), snapshot);
        for (String locale : List.of("zh", "en")) {
            ComplianceRuleEngine.EvaluationResult result = engine.evaluate(facts, match.getDetectedSdks(), web, store, snapshot, locale);
            ComplianceFindingVO check = result.getChecks().stream().filter(item -> code.equals(item.getRuleCode())).findFirst().orElseThrow();
            assertOutcome(check, expected, anchor, code + "/" + slot + "/" + locale);
        }
    }

    private ObjectNode inputs(JsonNode row, String slot) {
        ObjectNode values = row.required("scope").deepCopy();
        if (OUTSIDE.equals(slot)) {
            values.setAll((ObjectNode) row.required("risk"));
        }
        if (!MISSING.equals(slot) && !FAILURE.equals(slot)) {
            values.setAll((ObjectNode) row.required(slot));
        }
        return values;
    }

    private ScanFacts facts(String platform, ObjectNode values) {
        ScanRequestDTO request = new ScanRequestDTO();
        request.setEvidenceProtocolVersion(ComplianceEngineConstant.EVIDENCE_PROTOCOL_VERSION);
        request.setPlatform(platform);
        request.setAppIdentifier("org.sample.focus");
        request.setBuildIdentifier(BUILD);
        request.setCheckDeepLinks(values.path("checkDeepLinks").asBoolean());
        values.remove("checkDeepLinks");
        List<EvidenceInputDTO> observations = new ArrayList<>();
        for (Map.Entry<String, JsonNode> entry : values.properties()) {
            EvidenceCode key = EvidenceCode.fromCode(entry.getKey());
            EvidenceScope scope = EvidenceScope.FORM;
            if (key == EvidenceCode.BINARY_HYGIENE_FLAGS) {
                scope = EvidenceScope.EXTERNAL_CHECKS;
            } else if (key == EvidenceCode.SDK_MANIFEST_FILES) {
                scope = EvidenceScope.IPA;
            }
            EvidenceInputDTO item = new EvidenceInputDTO(key, scope.getSource(), scope, null,
                    CollectionStatus.COMPLETE, entry.getValue(), key.getCode(), Instant.EPOCH, "fixture", BUILD, null);
            observations.add(item);
        }
        request.setEvidence(observations);
        return EvidenceResolver.resolve(request);
    }

    private StoreApiProbeVO store(ObjectNode values) {
        StoreApiProbeVO store = new StoreApiProbeVO();
        store.setConnected(true);
        if (values.has("product")) {
            store.setProvider(ComplianceEngineConstant.STORE_API_APPLE_ASC);
            store.setIapQueryComplete(true);
            store.getIapProductStates().put("current", values.remove("product").asText());
        } else if (values.has("vitals")) {
            store.setProvider(ComplianceEngineConstant.STORE_API_GOOGLE_PLAY);
            store.setVitalsWindowEnd(LocalDate.of(2026, 12, 1));
            JsonNode rates = values.remove("vitals");
            store.setUserPerceivedCrashRate(rates.get(0).doubleValue());
            store.setUserPerceivedAnrRate(rates.get(1).doubleValue());
        } else {
            return null;
        }
        return store;
    }

    private void assertOutcome(ComplianceFindingVO check, CheckStatus expected, EvidenceCode anchor, String name) {
        Assertions.assertEquals(expected, check.getStatus(), name + " " + check.getSummary());
        Assertions.assertTrue(check.getEvidenceCodes().contains(anchor), name + " 缺少 " + anchor);
        Assertions.assertFalse(check.getSummary().isBlank(), name);
        List<String> points = snapshot.getCheckpointCodeListByRule(check.getRuleCode());
        Assertions.assertEquals(points, check.getPolicyCheckpointCodes(), name);
        if (expected == CheckStatus.ERROR) {
            Assertions.assertTrue(check.getSummary().equals(CheckReason.COLLECTION.description("zh"))
                    || check.getSummary().equals(CheckReason.COLLECTION.description("en")), name);
        }
        if (expected == CheckStatus.FAILED) {
            Assertions.assertNotEquals(check.getRuleCode(), check.getTitle(), name);
            Assertions.assertFalse(check.getRemediationStepsMd().isBlank(), name);
        } else {
            Assertions.assertNull(check.getSeverity(), name);
        }
    }
}
