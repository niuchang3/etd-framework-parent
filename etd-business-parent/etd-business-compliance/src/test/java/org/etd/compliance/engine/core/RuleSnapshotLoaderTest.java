package org.etd.compliance.engine.core;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.lang.reflect.RecordComponent;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.model.RuleArchive;
import org.etd.compliance.engine.entity.ComplianceRuleDefinitionEntity;
import org.etd.compliance.engine.entity.ComplianceRuleReleaseEntity;
import org.etd.compliance.engine.mapper.ComplianceRuleReleaseMapper;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

/** 通过实际加载入口验证异常内容不会被替换为默认规则或全球市场。 */
class RuleSnapshotLoaderTest {

    private final ComplianceRuleReleaseMapper releases = Mockito.mock(ComplianceRuleReleaseMapper.class);
    private final ComplianceRuleDefinitionEntity rule = new ComplianceRuleDefinitionEntity();
    private final ComplianceRuleReleaseEntity release = new ComplianceRuleReleaseEntity();
    private RuleSnapshotLoader loader;

    @BeforeEach
    void prepare() {
        loader = new RuleSnapshotLoader(releases);
        release.setReleaseVersion("test");
        release.setPublishedAt(Instant.EPOCH);
        Mockito.when(releases.selectActive()).thenReturn(release);
        rule.setRuleCode("sample");
        rule.setConditionJson("{}");
        rule.setTargetMarketsJson("[\"US\"]");
        release.setReleaseStatus("PUBLISHED");
        release.setExecutorVersion(ComplianceEngineConstant.EXECUTOR_VERSION);
    }

    @Test
    void historicalExecutorIsReadableButCannotBeActivated() {
        release.setExecutorVersion("previous");
        freeze();
        Mockito.when(releases.selectByVersion("test")).thenReturn(release);
        Assertions.assertEquals("sample", loader.readPublished("test").getRules().getFirst().getRuleCode());
        RuleLoadException ex = Assertions.assertThrows(RuleLoadException.class, loader::load);
        Assertions.assertEquals("executorVersion", ex.field);
    }

    private void freeze() {
        ObjectMapper mapper = new ObjectMapper();
        Map<String, Object> data = new HashMap<>();
        for (RecordComponent field : RuleArchive.class.getRecordComponents()) {
            data.put(field.getName(), List.of());
        }
        if (ComplianceEngineConstant.EXECUTOR_VERSION.equals(release.getExecutorVersion())) {
            Map<String, Object> header = Map.of("id", 1, "edition", "test", "sourceUrl", "https://developer.apple.com",
                    "verifiedAt", "2026-01-01T00:00:00Z", "expectedCount", 1, "entries", List.of());
            List<Object> lists = List.of(header);
            data.put("appleLists", lists);
        } else {
            data.remove("appleLists");
        }
        data.put("executorVersion", release.getExecutorVersion());
        data.put("rules", List.of(rule));
        String json = mapper.valueToTree(data).toString();
        release.setSnapshotJson(json);
        release.setSnapshotHash(RuleSnapshotLoader.digest(json));
    }

    @Test
    void rejectsUnpublishedAndFutureReleases() {
        release.setPublishedAt(Instant.MAX);
        assertLoadError("release", "publishedAt");
        Mockito.when(releases.selectActive()).thenReturn(null);
        assertLoadError("release", "releaseVersion");
    }

    @Test
    void rejectsChangedDigestAndIncompatibleExecutor() {
        freeze();
        release.setSnapshotJson(release.getSnapshotJson() + " ");
        RuleLoadException invalid = Assertions.assertThrows(RuleLoadException.class, loader::load);
        Assertions.assertEquals("snapshotHash", invalid.field);
        release.setExecutorVersion("other");
        assertLoadError("test", "executorVersion");
    }

    @Test
    void malformedJsonCannotChangeRuleScope() {
        for (String markets : List.of("", "{", "null", "{}", "[12]", "[\"US\"] []")) {
            rule.setTargetMarketsJson(markets);
            assertLoadError("sample", "targetMarkets");
        }
        rule.setTargetMarketsJson(null);
        assertLoadError("sample", "targetMarkets");
    }

    @Test
    void rejectsDuplicateKeysAndReportsLoadError() {
        rule.setConditionJson("{\"a\":true,\"a\":false}");
        freeze();
        RuleEvaluatorRegistry registry = new RuleEvaluatorRegistry();
        RuleConfigurationValidator validator = new RuleConfigurationValidator(registry);
        RuleEngineSnapshotManager manager = new RuleEngineSnapshotManager(loader, validator);
        RuleEngineSnapshotManager.Inspection result = manager.reload();
        Assertions.assertFalse(result.applied());
        Assertions.assertEquals("condition", result.validation().getErrors().getFirst().field());
        Assertions.assertEquals("sample", result.validation().getErrors().getFirst().ruleCode());
        Assertions.assertThrows(IllegalStateException.class, manager::getSnapshot);
    }

    private void assertLoadError(String code, String field) {
        freeze();
        RuleLoadException problem = Assertions.assertThrows(RuleLoadException.class, loader::load);
        Assertions.assertEquals(code, problem.code);
        Assertions.assertEquals(field, problem.field);
    }
}
