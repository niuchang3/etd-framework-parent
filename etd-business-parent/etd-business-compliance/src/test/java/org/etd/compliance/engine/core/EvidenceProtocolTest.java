package org.etd.compliance.engine.core;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.Instant;
import java.util.List;
import org.etd.compliance.engine.constant.CollectionIssue;
import org.etd.compliance.engine.constant.CollectionStatus;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.constant.EvidenceCode;
import org.etd.compliance.engine.constant.EvidenceScope;
import org.etd.compliance.engine.controller.dto.EvidenceInputDTO;
import org.etd.compliance.engine.controller.dto.ScanRequestDTO;
import org.etd.compliance.engine.controller.vo.AppAdsTxtProbeVO;
import org.etd.compliance.engine.controller.vo.StoreApiProbeVO;
import org.etd.compliance.engine.model.EvidenceIndex;
import org.etd.compliance.engine.model.ScanEvidence;
import org.etd.compliance.engine.model.ScanFacts;
import org.etd.framework.common.core.exception.ApiRuntimeException;
import org.etd.framework.starter.web.WebJacksonConfig;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.env.StandardEnvironment;

/** 通过实际 HTTP 映射器读取采集端 JSON，校验采集边界和脱敏投影。 */
class EvidenceProtocolTest {
    private static final String SAMPLE = """
            {"platform":"android","appIdentifier":"org.demo","buildIdentifier":"file-1","evidenceProtocolVersion":"1.1",
             "evidence":[{"sourceType":"PROJECT_CONFIG","collectionScope":"ANDROID_MANIFEST",
             "evidenceCode":"permissions","collectionStatus":"COMPLETE","value":[],
             "sourceLocation":"AndroidManifest.xml","collectedAt":"2026-12-23T10:15:00.000Z",
             "collectorVersion":"web-2.1","buildIdentifier":"file-1"}]}
            """;
    private final StandardEnvironment environment = new StandardEnvironment();
    private final ObjectMapper mapper = new WebJacksonConfig().objectMapper(environment);

    @Test
    void acceptsCompleteEmptyAndBindsTheOriginalInstant() throws Exception {
        ScanRequestDTO request = mapper.readValue(SAMPLE, ScanRequestDTO.class);
        ScanFacts facts = EvidenceResolver.resolve(request);
        Assertions.assertTrue(facts.getPermissions().isEmpty());
        ScanEvidence item = facts.getEvidence().getReportEvidence().getFirst();
        Assertions.assertEquals(Instant.parse("2026-12-23T10:15:00Z"), item.collectedAt());
        Assertions.assertEquals(EvidenceScope.ANDROID_MANIFEST, item.collectionScope());
        Assertions.assertNull(item.collectionIssue());
        JsonNode report = mapper.valueToTree(item);
        Assertions.assertEquals("ANDROID_MANIFEST", report.path("collectionScope").asText());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "1.0", "2.0", "1.0.0"})
    void rejectsMissingOrMismatchedProtocol(String version) throws Exception {
        ScanRequestDTO request = mapper.readValue(SAMPLE, ScanRequestDTO.class);
        request.setEvidenceProtocolVersion(version.isEmpty() ? null : version);
        reject(request);
    }

    @ParameterizedTest
    @ValueSource(strings = {"confidence", "currentBuild", "rawFile", "errorMessage"})
    void rejectsExtraObservationProperties(String property) throws Exception {
        ObjectNode root = (ObjectNode) mapper.readTree(SAMPLE);
        ObjectNode item = (ObjectNode) root.at("/evidence/0");
        item.put(property, "unexpected");
        Assertions.assertThrows(JsonProcessingException.class, () -> mapper.treeToValue(root, ScanRequestDTO.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"collectionScope:INFO_PLIST", "collectionScope:APK", "sourceType:WEB_PROBE",
            "collectionStatus:CONFLICT", "collectionStatus:PARTIAL", "collectionIssue:PARSE_FAILED",
            "evidenceCode:rawDependencies", "sourceLocation:../local", "sourceLocation:/private/input",
            "sourceLocation:C:/local", "sourceLocation:file?token=unsafe", "sourceLocation:folder/.."})
    void rejectsScopeValueAndPathMismatch(String field) throws Exception {
        ObjectNode root = (ObjectNode) mapper.readTree(SAMPLE);
        ObjectNode item = (ObjectNode) root.at("/evidence/0");
        String[] pair = field.split(":", 2);
        item.put(pair[0], pair[1]);
        ScanRequestDTO request = mapper.treeToValue(root, ScanRequestDTO.class);
        reject(request);
    }

    @Test
    void localFailureKeepsReasonWithoutInventingAValue() throws Exception {
        ObjectNode root = (ObjectNode) mapper.readTree(SAMPLE);
        ObjectNode item = (ObjectNode) root.at("/evidence/0");
        item.put("collectionStatus", "COLLECTION_FAILED");
        item.put("collectionIssue", "PARSE_FAILED");
        reject(mapper.treeToValue(root, ScanRequestDTO.class));
        item.remove("value");
        ScanRequestDTO request = mapper.treeToValue(root, ScanRequestDTO.class);
        ScanFacts facts = EvidenceResolver.resolve(request);
        Assertions.assertNull(facts.getPermissions());
        Assertions.assertEquals(CollectionStatus.COLLECTION_FAILED, facts.getEvidence().status(EvidenceCode.PERMISSIONS));
        JsonNode history = mapper.valueToTree(facts.getEvidence().getHistorySnapshot());
        Assertions.assertEquals("PARSE_FAILED", history.at("/observations/0/collectionIssue").asText());
        item.put("collectionIssue", "PROBE_FAILED");
        reject(mapper.treeToValue(root, ScanRequestDTO.class));
    }

    @Test
    void separatesEcosystemsEvenWhenIdentifiersAreEqual() throws Exception {
        ScanRequestDTO request = mapper.readValue(SAMPLE, ScanRequestDTO.class);
        EvidenceInputDTO npm = dependency(EvidenceScope.NPM);
        EvidenceInputDTO flutter = dependency(EvidenceScope.FLUTTER);
        List<EvidenceInputDTO> single = List.of(npm);
        request.setEvidence(single);
        Assertions.assertTrue(EvidenceResolver.resolve(request).getEvidence().hasScopedDependencies());
        List<EvidenceInputDTO> both = List.of(npm, flutter);
        request.setEvidence(both);
        ScanFacts facts = EvidenceResolver.resolve(request);
        Assertions.assertNull(facts.getRawDependencies());
        Assertions.assertEquals(CollectionStatus.CONFLICT, facts.getEvidence().status(EvidenceCode.RAW_DEPENDENCIES));
    }

    private EvidenceInputDTO dependency(EvidenceScope scope) {
        JsonNode value = mapper.createArrayNode().add("example");
        return new EvidenceInputDTO(EvidenceCode.RAW_DEPENDENCIES, scope.getSource(), scope, null,
                CollectionStatus.COMPLETE, value, "project/dependencies", Instant.EPOCH, "web-2.1", "file-1", null);
    }

    @Test
    void onlineFailuresKeepOnlySafeDiagnosticsAndNeverSubstituteThePublishedVersion() throws Exception {
        AppAdsTxtProbeVO web = new AppAdsTxtProbeVO();
        web.setPrivacyPolicyUrl("https://example.org/?private=data");
        web.setPrivacyPolicyHttpStatus(503);
        StoreApiProbeVO store = new StoreApiProbeVO();
        store.setProvider(ComplianceEngineConstant.STORE_API_APPLE_PUBLIC);
        store.setStoreVersion("old");
        store.setErrorMessage("private");
        EvidenceIndex index = new EvidenceIndex();
        OnlineEvidence online = new OnlineEvidence(index, "file-1", "1.0");
        online.addProbes(web, store);
        List<ScanEvidence> evidence = index.getReportEvidence();
        Assertions.assertEquals(EvidenceScope.WEB_RESOURCE, evidence.getFirst().collectionScope());
        Assertions.assertEquals(EvidenceScope.PUBLIC_LISTING, evidence.getLast().collectionScope());
        Assertions.assertFalse(evidence.getLast().currentBuild());
        for (ScanEvidence item : evidence) {
            Assertions.assertEquals(CollectionIssue.PROBE_FAILED, item.collectionIssue());
            Assertions.assertNull(item.value());
        }
        Assertions.assertFalse(mapper.writeValueAsString(index.getHistorySnapshot()).contains("private"));
    }

    private void reject(ScanRequestDTO request) {
        Assertions.assertThrows(ApiRuntimeException.class, () -> EvidenceResolver.resolve(request));
    }
}
