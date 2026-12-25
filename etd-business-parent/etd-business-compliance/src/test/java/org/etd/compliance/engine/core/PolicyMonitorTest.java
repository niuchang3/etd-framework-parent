package org.etd.compliance.engine.core;

import java.sql.Connection;
import java.util.List;
import org.etd.compliance.engine.model.PolicyImpact;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/** 使用真实初始化目录和离线正文验证提取、差异及影响边界。 */
class PolicyMonitorTest {
    private static final String APPLE = "https://developer.apple.com/";
    private static final String TYPE = "OFFICIAL_HTML";

    @Test
    void ignoresNavigationButKeepsEffectiveDatesAndRepeats() {
        String html = "<title>Official</title><main><nav>Menu</nav><p>Last updated: 2026-08-31</p>"
                + "<p>4.8 Apps must offer login by August 31, 2027.</p><script>nonce</script><p>"
                + "Original policy text. ".repeat(5) + "</p></main>";
        String text = PolicyDocument.extract(TYPE, html, "Official");
        Assertions.assertThrows(IllegalArgumentException.class, () -> PolicyDocument.extract(TYPE, html, "Other title"));
        String other = html.replace("Menu", "Docs").replace("nonce", "random").replace("2026", "2027");
        Assertions.assertEquals(text, PolicyDocument.extract(TYPE, other, "Official"));
        Assertions.assertTrue(text.contains("August 31, 2027"));
        PolicyDifference diff = PolicyDifference.compare("line\nline\nold", "line\nnew");
        PolicyDifference subsection = PolicyDifference.compare("4.8 Login\nOld", "4.8 Login\nNew");
        Assertions.assertTrue(subsection.sectionNumbers().contains("4.8"));
        Assertions.assertEquals(List.of("line", "old"), diff.removed());
        Assertions.assertEquals(List.of("new"), diff.added());
        Assertions.assertFalse(PolicyDifference.compare("a\nb", "b\na").added().isEmpty());
    }

    @Test
    void rejectsFakeSuccessAndDocumentChanges() {
        String error = "<title>Page Not Found - Apple Developer</title>" + "content".repeat(60);
        Assertions.assertThrows(IllegalArgumentException.class, () -> PolicyDocument.extract(TYPE, error, "Official"));
        Assertions.assertThrows(IllegalArgumentException.class, () -> PolicyDocument.extract(TYPE, "<title>App</title>", "Official"));
        Assertions.assertFalse(PolicyDocument.sameDocument(APPLE + "policy", APPLE + "sign-in"));
        Assertions.assertFalse(PolicyDocument.sameDocument(APPLE, "https://example.org/"));
        Assertions.assertFalse(PolicyDocument.sameDocument(APPLE + "a", APPLE + "a?other=1"));
    }

    @Test
    void tracesWholeSourceAndPrioritizesOnlyExactNumber() throws Exception {
        ComplianceSqlCatalogConsistencyTest catalog = new ComplianceSqlCatalogConsistencyTest();
        try (Connection connection = catalog.openH2WithComplianceSql()) {
            RuleEngineSnapshot snapshot = catalog.buildSnapshotFromDatabase(connection);
            PolicyDifference diff = PolicyDifference.compare("4.8 Login", "4.8 Apps must update by August 31, 2027");
            PolicyImpact impact = PolicyImpactAnalyzer.analyze(snapshot, "apple_review_guidelines",
                    APPLE + "app-store/review/guidelines/", diff);
            Assertions.assertEquals(List.of("APPLE_48"), impact.locatedClauseCodes());
            Assertions.assertEquals(List.of("August 31, 2027"), impact.dates());
            Assertions.assertFalse(impact.scope().isEmpty());
            Assertions.assertTrue(impact.clauses().size() > 1);
            Assertions.assertFalse(impact.links().isEmpty());
            Assertions.assertFalse(impact.checkpoints().isEmpty());
            PolicyImpact sdk = PolicyImpactAnalyzer.analyze(snapshot, "apple_third_party_sdk_req",
                    APPLE + "support/third-party-SDK-requirements/", diff);
            Assertions.assertTrue(sdk.linked());
            Assertions.assertTrue(sdk.sourceSdkCodes().size() >= 86);
            PolicyImpact unrelated = PolicyImpactAnalyzer.analyze(snapshot, "apple_review_guidelines", APPLE, diff);
            Assertions.assertFalse(unrelated.linked());
            Assertions.assertTrue(unrelated.clauses().isEmpty());
        }
    }
}
