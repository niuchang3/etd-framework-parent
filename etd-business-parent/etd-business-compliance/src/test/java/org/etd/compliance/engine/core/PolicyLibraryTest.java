package org.etd.compliance.engine.core;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder;
import java.sql.Connection;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import org.etd.compliance.engine.controller.vo.PolicyLibraryVO;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.model.RuleValidationResult;
import org.etd.compliance.engine.service.ComplianceCatalogService;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mockito;
import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.transaction.managed.ManagedTransactionFactory;
import org.etd.compliance.engine.mapper.CompliancePolicySourceMapper;
import org.etd.compliance.engine.mapper.CompliancePolicyClauseMapper;
import org.etd.compliance.engine.mapper.CompliancePolicyRequirementMapper;
import org.etd.compliance.engine.mapper.CompliancePolicyCheckpointMapper;
import org.etd.compliance.engine.mapper.CompliancePolicyCheckpointRuleMapper;
import org.etd.compliance.engine.model.PolicyLibrary;
import org.etd.compliance.engine.converter.PolicyLibraryConverter;
import org.etd.compliance.engine.entity.CompliancePolicySourceEntity;

/** 通过正式 Mapper 读取测试数据库，验证政策目录的字段映射与关联。 */
class PolicyLibraryTest {

    private final ComplianceSqlCatalogConsistencyTest catalog = new ComplianceSqlCatalogConsistencyTest();
    private final RuleEvaluatorRegistry registry = new RuleEvaluatorRegistry();
    private final RuleConfigurationValidator validator = new RuleConfigurationValidator(registry);

    @Test
    void keepsUnmappedAndManualItemsSeparateFromFormalLinks() throws Exception {
        try (Connection connection = catalog.openH2WithComplianceSql()) {
            RuleEngineSnapshot snapshot = catalog.buildSnapshotFromDatabase(connection);
            RuleEngineSnapshotManager manager = Mockito.mock(RuleEngineSnapshotManager.class);
            Mockito.when(manager.getSnapshot()).thenReturn(snapshot);
            SdkFingerprintMatcher matcher = new SdkFingerprintMatcher();
            ComplianceCatalogService service = new ComplianceCatalogService(manager, matcher);
            PolicyLibraryVO view = service.buildPolicyLibrary("zh", null);
            PolicyLibrary library = view.library();
            Assertions.assertEquals(snapshot.getReleaseVersion(), view.releaseVersion());
            Assertions.assertEquals(snapshot.getRules().size(), view.ruleList().size());
            Assertions.assertTrue(library.sourceList().stream().allMatch(PolicyLibrary.Source::official));
            Assertions.assertEquals(77, library.clauseList().size());
            Assertions.assertEquals(79, library.requirementList().size());
            Assertions.assertEquals(95, library.checkpointList().size());
            Assertions.assertEquals(123, library.checkpointRuleList().size());
            Assertions.assertEquals(105, snapshot.getCheckpointCodesByRule().size());
            List<String> points = snapshot.getCheckpointCodeListByRule("PRIVACY_ACCOUNT_DELETION_MISSING");
            Assertions.assertTrue(points.contains("APPLE_DELETE_ENTRY"));
            Assertions.assertFalse(points.contains("APPLE_DELETE_VISIBLE"));
            Assertions.assertTrue(snapshot.getCheckpointCodeListByRule("ANDROID_DEBUGGABLE_ENABLED").isEmpty());
            Assertions.assertTrue(library.checkpointList().stream()
                    .anyMatch(point -> point.checkpointCode().equals("APPLE_DELETE_VISIBLE")));
            Assertions.assertThrows(UnsupportedOperationException.class, points::clear);
        }
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "update compliance_policy_clause set source_code='community' where clause_code='APPLE_511V' | policy.clause",
            "update compliance_policy_source set official=false where source_code='apple_delete' | policy.clause",
            "update compliance_policy_clause set data_status=0 where clause_code='APPLE_511V' | policy.requirement",
            "update compliance_policy_requirement set del_flag=1 where requirement_code='APPLE_DELETE' | policy.checkpoint",
            "update compliance_policy_requirement set market_code='XX' where requirement_code='APPLE_DELETE' | policy.requirement",
            "update compliance_policy_requirement set effective_on='2027-01-01', ends_on='2026-01-01' "
                    + "where requirement_code='APPLE_DELETE' | policy.effectiveOn",
            "update compliance_policy_checkpoint set review_boundary=' ' where checkpoint_code='APPLE_DELETE_ENTRY' "
                    + "| policy.checkpoint",
            "update compliance_policy_checkpoint_rule set rule_code='MISSING' where checkpoint_code='APPLE_DELETE_ENTRY' "
                    + "| policy.checkpointRule",
            "update compliance_policy_checkpoint_rule set rule_code='ANDROID_DEBUGGABLE_ENABLED' "
                    + "where checkpoint_code='APPLE_DELETE_ENTRY' | policy.scope"
    })
    void rejectsBrokenPolicyChainWithoutChangingActiveSnapshot(String update, String expectedField) throws Exception {
        try (Connection connection = catalog.openH2WithComplianceSql();
                Statement statement = connection.createStatement()) {
            RuleEngineSnapshot current = catalog.buildSnapshotFromDatabase(connection);
            Assertions.assertTrue(statement.executeUpdate(update) > 0);
            RuleEngineSnapshot candidate = catalog.buildSnapshotFromDatabase(connection);
            RuleSnapshotLoader loader = Mockito.mock(RuleSnapshotLoader.class);
            Mockito.when(loader.load()).thenReturn(current, candidate);
            RuleEngineSnapshotManager manager = new RuleEngineSnapshotManager(loader, validator);
            manager.init();
            RuleEngineSnapshotManager.Inspection inspection = manager.reload();
            Assertions.assertFalse(inspection.applied());
            Assertions.assertSame(current, manager.getSnapshot());
            List<RuleValidationResult.Issue> issues = inspection.validation().getErrors();
            Assertions.assertTrue(issues.stream().anyMatch(issue -> issue.field().equals(expectedField)), issues.toString());
        }
    }

    static PolicyLibrary loadPolicies(Connection connection) {
        Properties options = new Properties();
        options.setProperty("closeConnection", "false");
        ManagedTransactionFactory transactions = new ManagedTransactionFactory();
        transactions.setProperties(options);
        UnpooledDataSource dataSource = new UnpooledDataSource();
        Environment environment = new Environment("catalog", transactions, dataSource);
        MybatisConfiguration configuration = new MybatisConfiguration(environment);
        configuration.addMapper(CompliancePolicySourceMapper.class);
        configuration.addMapper(CompliancePolicyClauseMapper.class);
        configuration.addMapper(CompliancePolicyRequirementMapper.class);
        configuration.addMapper(CompliancePolicyCheckpointMapper.class);
        configuration.addMapper(CompliancePolicyCheckpointRuleMapper.class);
        SqlSessionFactory factory = new MybatisSqlSessionFactoryBuilder().build(configuration);
        try (SqlSession session = factory.openSession(connection)) {
            CompliancePolicySourceMapper source = session.getMapper(CompliancePolicySourceMapper.class);
            CompliancePolicyClauseMapper clause = session.getMapper(CompliancePolicyClauseMapper.class);
            CompliancePolicyRequirementMapper requirement = session.getMapper(CompliancePolicyRequirementMapper.class);
            CompliancePolicyCheckpointMapper checkpoint = session.getMapper(CompliancePolicyCheckpointMapper.class);
            CompliancePolicyCheckpointRuleMapper checkpointRule = session.getMapper(CompliancePolicyCheckpointRuleMapper.class);
            PolicyLibraryConverter converter = PolicyLibraryConverter.INSTANCE;
            Map<String, Object> filter = Map.of("data_status", 1, "official", true);
            List<CompliancePolicySourceEntity> official = source.selectByMap(filter);
            Map<String, Object> enabled = Map.of("data_status", 1);
            List<PolicyLibrary.Source> sources = converter.toSourceList(official);
            List<PolicyLibrary.Clause> clauses = converter.toClauseList(clause.selectByMap(enabled));
            List<PolicyLibrary.Requirement> requirements = converter.toRequirementList(requirement.selectByMap(enabled));
            List<PolicyLibrary.Checkpoint> points = converter.toCheckpointList(checkpoint.selectByMap(enabled));
            List<PolicyLibrary.CheckpointRule> links = converter.toCheckpointRuleList(checkpointRule.selectByMap(enabled));
            return new PolicyLibrary(sources, clauses, requirements, points, links);
        }
    }
}
