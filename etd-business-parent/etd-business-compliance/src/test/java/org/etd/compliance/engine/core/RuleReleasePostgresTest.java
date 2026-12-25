package org.etd.compliance.engine.core;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder;
import com.baomidou.mybatisplus.core.MybatisXMLMapperBuilder;
import com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.SqlSessionFactory;
import org.etd.compliance.engine.biz.PolicyMonitorBizService;
import org.etd.compliance.engine.biz.ReleaseSynchronization;
import org.etd.compliance.engine.biz.RuleReleaseBizService;
import org.etd.compliance.engine.config.ComplianceProbeProperties;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.controller.dto.EvidenceInputDTO;
import org.etd.compliance.engine.controller.dto.ScanRequestDTO;
import org.etd.compliance.engine.controller.vo.ComplianceFindingVO;
import org.etd.compliance.engine.controller.vo.ScanReportVO;
import org.etd.compliance.engine.controller.vo.SdkLibraryVO;
import org.etd.compliance.engine.entity.CompliancePolicySourceEntity;
import org.etd.compliance.engine.entity.ComplianceScanHistoryEntity;
import org.etd.compliance.engine.mapper.CompliancePolicySourceMapper;
import org.etd.compliance.engine.mapper.ComplianceRuleReleaseMapper;
import org.etd.compliance.engine.mapper.ComplianceScanHistoryMapper;
import org.etd.compliance.engine.mapper.ComplianceUnknownSdkStatMapper;
import org.etd.compliance.engine.mapper.PolicyObservationMapper;
import org.etd.compliance.engine.model.HistoricalCheck;
import org.etd.compliance.engine.model.PolicyChange;
import org.etd.compliance.engine.model.PolicyChangeDetail;
import org.etd.compliance.engine.model.PolicyCheck;
import org.etd.compliance.engine.model.PolicyFetch;
import org.etd.compliance.engine.model.ReleaseTransition;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.service.ComplianceCatalogService;
import org.etd.compliance.engine.service.ComplianceScanService;
import org.etd.compliance.engine.service.PolicyObservationService;
import org.etd.compliance.engine.service.PolicySourceMonitorService;
import org.etd.compliance.engine.service.RuleReleaseService;
import org.etd.framework.common.core.exception.ApiRuntimeException;
import org.etd.framework.starter.mybaits.fill.handler.extend.DefaultDataFillHandler;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mybatis.spring.SqlSessionTemplate;
import org.mybatis.spring.transaction.SpringManagedTransactionFactory;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

/** 真实 PostgreSQL 发布回归，仅使用本次创建的隔离 schema，两个并发事务使用独立连接。 */
@EnabledIfEnvironmentVariable(named = "COMPLIANCE_TEST_JDBC_URL", matches = "jdbc:postgresql:.*")
class RuleReleasePostgresTest {
    private static final String TARGET = "2099.1";
    private final DriverManagerDataSource source = new DriverManagerDataSource();
    private TransactionTemplate transactions;
    private RuleEngineSnapshotManager manager;
    private RuleReleaseBizService publisher;
    private RuleReleaseService releases;
    private ReleaseSynchronization node;
    private JdbcTemplate jdbc;
    private SqlSessionTemplate template;
    private ComplianceScanService scanner;
    private PolicyMonitorBizService workflow;
    private PolicyObservationService observations;
    private PolicySourceMonitorService monitor;

    @Test
    void publishesOnlyReviewedFrozenContentAndRollsBackAtomically() throws Exception {
        source.setUrl(System.getenv("COMPLIANCE_TEST_JDBC_URL"));
        source.setUsername(System.getenv("COMPLIANCE_TEST_JDBC_USER"));
        source.setPassword(System.getenv("COMPLIANCE_TEST_JDBC_PASSWORD"));
        String schema = "release_test_" + UUID.randomUUID().toString().replace("-", "");
        try (Connection admin = source.getConnection(); Statement sql = admin.createStatement()) {
            sql.execute("create schema " + schema);
            try (GenericApplicationContext context = new GenericApplicationContext()) {
                context.refresh();
                initialize(schema, context);
                RuleEngineSnapshot original = manager.getSnapshot();
                String active = original.getReleaseVersion();
                verifySdkLibrary();
                Long changeId = verifyPolicyMonitoring();
                scanBuild("ios");
                Assertions.assertTrue(scanner.listPolicyRechecks(changeId, null).isEmpty());
                freezeAndVerify(active);
                ReleaseTransition publish = new ReleaseTransition(1, active, 0, "PUBLISHED", null, null);
                verifyFailedTransaction(publish, active);
                RuleEngineSnapshot beforePublish = manager.getSnapshot();
                Assertions.assertEquals(original.getSnapshotHash(), beforePublish.getSnapshotHash());
                verifyConcurrentPublish(publish);
                // 提交后节点才允许同步，已经持有的请求仍可读取旧内容。
                Assertions.assertSame(beforePublish, manager.getSnapshot());
                node.tick();
                Assertions.assertEquals(TARGET, manager.getSnapshot().getReleaseVersion());
                Assertions.assertNotEquals(original.getSnapshotHash(), manager.getSnapshot().getSnapshotHash());
                verifyChangeResolution(changeId, original);
                Assertions.assertEquals(1, scanner.listPolicyRechecks(changeId, null).size());
                scanBuild("ios");
                Assertions.assertTrue(scanner.listPolicyRechecks(changeId, null).isEmpty());
                ScanReportVO report = scanBuild("android");
                verifyRollback(original);
                verifyHistoricalChecks(report);
                verifySchedule(active);
            } finally {
                sql.execute("drop schema " + schema + " cascade");
            }
        }
    }

    private void verifySdkLibrary() {
        SdkFingerprintMatcher matcher = new SdkFingerprintMatcher();
        ComplianceCatalogService catalog = new ComplianceCatalogService(manager, matcher);
        SdkLibraryVO library = catalog.buildSdkLibrary();
        Assertions.assertTrue(library.ruleCodes().get("google_play_billing").contains("ANDROID_PLAY_BILLING_LIBRARY_MIN_VERSION"));
        Assertions.assertTrue(library.ruleCodes().get("stripe_sdk").contains("PAY_APPLE_311_CONFLICT"));
        Assertions.assertEquals(manager.getSnapshot().getSnapshotHash(), library.snapshotHash());
        Assertions.assertEquals(86, library.appleList().expectedCount());
        Assertions.assertEquals(86, library.coveredAppleModules().size());
        invalidSdkChange("update compliance_sdk_apple_entry set data_status=0 where official_name='Flutter'");
        invalidSdkChange("update compliance_sdk_apple_entry set sdk_code='absent' where official_name='Flutter'");
        invalidSdkChange("update compliance_sdk_catalog set data_status=0 where product_code='firebase'");
        invalidSdkChange("update compliance_sdk_source set data_status=0 where sdk_code='firebase_auth'");
        invalidSdkChange("update compliance_sdk_fingerprint set sdk_code='absent' where sdk_code='firebase_core'");
        invalidSdkChange("update compliance_sdk_dependency set target_code='absent'");
        invalidSdkChange("update compliance_sdk_version_rule set effective_until=effective_from where sdk_code='google_play_billing'");
        invalidSdkChange("update compliance_sdk_data_practice set activation='invalid' where sdk_code='google_admob'");
        invalidSdkChange("update compliance_sdk_policy set source_code='absent' where sdk_code='google_admob'");
        invalidSdkChange("update compliance_sdk_fingerprint set match_mode='NAMESPACE' where sdk_code='firebase_auth'");
        Assertions.assertTrue(manager.validate().validation().isValid());
    }

    private void invalidSdkChange(String sql) {
        transactions.executeWithoutResult(tx -> {
            jdbc.update(sql);
            Assertions.assertFalse(manager.validate().validation().isValid(), sql);
            tx.setRollbackOnly();
        });
    }

    private void initialize(String schema, GenericApplicationContext context) throws Exception {
        Properties options = new Properties();
        options.setProperty("currentSchema", schema);
        source.setConnectionProperties(options);
        jdbc = new JdbcTemplate(source);
        Assertions.assertEquals(schema, jdbc.queryForObject("select current_schema()", String.class));
        for (String path : new String[]{"sql/compliance.sql", "sql/compliance_data.sql"}) {
            ClassPathResource resource = new ClassPathResource(path);
            String script = resource.getContentAsString(StandardCharsets.UTF_8);
            jdbc.execute(script);
        }
        ComplianceRuleReleaseMapper mapper = createMapper(context);
        RuleSnapshotLoader loader = new RuleSnapshotLoader(mapper);
        RuleEvaluatorRegistry registry = new RuleEvaluatorRegistry();
        RuleConfigurationValidator validator = new RuleConfigurationValidator(registry);
        ObjectMapper json = new ObjectMapper();
        RuleReleaseComparison comparison = new RuleReleaseComparison(json, validator);
        releases = new RuleReleaseService(mapper, loader);
        publisher = new RuleReleaseBizService(releases, validator, comparison);
        manager = new RuleEngineSnapshotManager(loader, validator);
        manager.init();
        node = new ReleaseSynchronization(releases, publisher, manager);
        scanner = createScanner(registry);
        DataSourceTransactionManager tx = new DataSourceTransactionManager(source);
        transactions = new TransactionTemplate(tx);
    }

    private ComplianceRuleReleaseMapper createMapper(GenericApplicationContext context) throws Exception {
        SpringManagedTransactionFactory factory = new SpringManagedTransactionFactory();
        Environment env = new Environment("test", factory, source);
        MybatisConfiguration conf = new MybatisConfiguration(env);
        DefaultDataFillHandler handler = new DefaultDataFillHandler();
        handler.setApplicationContext(context);
        GlobalConfigUtils.getGlobalConfig(conf).setMetaObjectHandler(handler);
        conf.addMapper(ComplianceRuleReleaseMapper.class);
        conf.addMapper(ComplianceScanHistoryMapper.class);
        conf.addMapper(ComplianceUnknownSdkStatMapper.class);
        conf.addMapper(CompliancePolicySourceMapper.class);
        conf.addMapper(PolicyObservationMapper.class);
        parseMapper(conf, "mapper/engine/ComplianceRuleReleaseMapper.xml");
        parseMapper(conf, "mapper/engine/PolicyObservationMapper.xml");
        parseMapper(conf, "mapper/engine/ComplianceScanHistoryMapper.xml");
        SqlSessionFactory sessions = new MybatisSqlSessionFactoryBuilder().build(conf);
        template = new SqlSessionTemplate(sessions);
        return template.getMapper(ComplianceRuleReleaseMapper.class);
    }

    private void parseMapper(MybatisConfiguration conf, String path) throws Exception {
        ClassPathResource xml = new ClassPathResource(path);
        try (InputStream input = xml.getInputStream()) {
            MybatisXMLMapperBuilder builder = new MybatisXMLMapperBuilder(input, conf, path, conf.getSqlFragments());
            builder.parse();
        }
    }

    private ComplianceScanService createScanner(RuleEvaluatorRegistry registry) {
        ComplianceProbeProperties properties = new ComplianceProbeProperties();
        ObjectMapper json = new ObjectMapper().findAndRegisterModules();
        SdkFingerprintMatcher matcher = new SdkFingerprintMatcher();
        DomainComplianceProber domains = new DomainComplianceProber(properties);
        StoreApiProbeService stores = new StoreApiProbeService(properties, json);
        ComplianceRuleEngine engine = new ComplianceRuleEngine(registry);
        ArtifactGenerator artifacts = new ArtifactGenerator();
        ComplianceUnknownSdkStatMapper stats = template.getMapper(ComplianceUnknownSdkStatMapper.class);
        ComplianceScanHistoryMapper histories = template.getMapper(ComplianceScanHistoryMapper.class);
        return new ComplianceScanService(manager, matcher, domains, stores, engine, artifacts, stats, histories, json);
    }

    private ScanReportVO scanBuild(String platform) {
        ScanRequestDTO input = new ScanRequestDTO();
        input.setEvidenceProtocolVersion(ComplianceEngineConstant.EVIDENCE_PROTOCOL_VERSION);
        input.setPlatform(platform);
        input.setAppIdentifier("org.example.release." + platform);
        input.setBuildIdentifier("release-test");
        input.setSkipDomainProbe(true);
        List<EvidenceInputDTO> observations = List.of();
        input.setEvidence(observations);
        return scanner.scan(input, "zh");
    }

    /** 回滚后仍应读取原版结论，版本或摘要任一不匹配都不得关联。 */
    private void verifyHistoricalChecks(ScanReportVO report) {
        ComplianceScanHistoryEntity history = scanner.listScanHistory(report.getAppIdentifier(), 1).getFirst();
        Long id = history.getId();
        String version = report.getReleaseVersion();
        String hash = report.getSnapshotHash();
        Assertions.assertEquals(TARGET, version);
        Assertions.assertEquals(version, history.getReleaseVersion());
        Assertions.assertEquals(hash, history.getSnapshotHash());
        Assertions.assertEquals(ComplianceEngineConstant.EVIDENCE_PROTOCOL_VERSION, history.getEvidenceProtocolVersion());
        Assertions.assertEquals(report.getExecutorVersion(), history.getExecutorVersion());
        Map<String, HistoricalCheck> checks = scanner.readStatuses(id, version, hash);
        Assertions.assertEquals(report.getChecks().size(), checks.size());
        for (ComplianceFindingVO item : report.getChecks()) {
            HistoricalCheck stored = checks.get(item.getRuleCode());
            Assertions.assertEquals(item.getStatus(), stored.status());
            Assertions.assertEquals(item.getEvidenceCodes(), stored.evidenceCodes());
        }
        RuleEngineSnapshot current = manager.getSnapshot();
        Assertions.assertThrows(ApiRuntimeException.class, () -> scanner.readStatuses(id, current.getReleaseVersion(), hash));
        Assertions.assertThrows(ApiRuntimeException.class, () -> scanner.readStatuses(id, version, current.getSnapshotHash()));
    }

    /** 两个采样使用同一加载修订时，迟到的结果不能覆盖已提交正文。 */
    private Long verifyPolicyMonitoring() {
        ComplianceProbeProperties properties = new ComplianceProbeProperties();
        ObjectMapper json = new ObjectMapper().findAndRegisterModules();
        monitor = new PolicySourceMonitorService(properties, template.getMapper(CompliancePolicySourceMapper.class));
        observations = new PolicyObservationService(template.getMapper(PolicyObservationMapper.class), json);
        workflow = new PolicyMonitorBizService(monitor, observations, manager, releases, transactions);
        String code = "apple_review_guidelines";
        CompliancePolicySourceEntity stale = findSource(code);
        PolicyCheck baseline = record(stale, "4.8 First");
        Assertions.assertTrue(baseline.baselineInitialized());
        Assertions.assertNotNull(record(stale, "stale").errorMessage());
        Assertions.assertFalse(record(findSource(code), "4.8 First").changed());
        verifyFailedSample(code, baseline.currentHash());
        Assertions.assertTrue(observations.listChanges(null, null, null).isEmpty());
        Assertions.assertTrue(record(findSource(code), "4.8 Updated").changed());
        PolicyChange change = observations.listChanges(code, "PENDING", null).getFirst();
        Assertions.assertTrue(observations.listChanges(code, null, change.id()).isEmpty());
        PolicyChangeDetail detail = observations.getDetail(change.id());
        Assertions.assertEquals("4.8 First", detail.previousText());
        Assertions.assertEquals(List.of("APPLE_48"), detail.impact().locatedClauseCodes());
        review(change.id(), "CONFIRMED", null);
        Assertions.assertThrows(ApiRuntimeException.class, () -> review(change.id(), "DISMISSED", null));
        Assertions.assertThrows(ApiRuntimeException.class, () -> review(change.id(), "RESOLVED", change.releaseVersion()));
        verifyAuxiliaryChange();
        verifyDismissal(code);
        return change.id();
    }

    private void verifyFailedSample(String code, String hash) {
        CompliancePolicySourceEntity item = findSource(code);
        PolicyFetch rejected = new PolicyFetch(403, item.getSourceUrl(), null, "HTTP 403");
        workflow.saveObservation(item, rejected, manager.getSnapshot());
        Assertions.assertEquals(hash, findSource(code).getLastContentHash());
        Assertions.assertEquals("HTTP 403", findSource(code).getLastError());
    }

    /** 正文恢复旧内容仍属于新变化，不得覆盖前一条审核记录。 */
    private void verifyDismissal(String code) {
        Assertions.assertNull(findSource(code).getLastError());
        Assertions.assertTrue(record(findSource(code), "4.8 First").changed());
        PolicyChange next = observations.listChanges(code, "PENDING", null).getFirst();
        Assertions.assertThrows(ApiRuntimeException.class, () -> review(next.id(), "DISMISSED", TARGET));
        review(next.id(), "DISMISSED", null);
        Assertions.assertEquals("DISMISSED", observations.requireChange(next.id()).reviewStatus());
        Assertions.assertThrows(ApiRuntimeException.class, () -> review(next.id(), "CONFIRMED", null));
    }

    private void verifyAuxiliaryChange() {
        String code = "simple_icons_catalog";
        record(findSource(code), "first");
        record(findSource(code), "second");
        PolicyChange clue = observations.listChanges(code, null, null).getFirst();
        Assertions.assertNull(clue.reviewStatus());
        Assertions.assertNull(observations.getDetail(clue.id()).impact());
        Assertions.assertThrows(ApiRuntimeException.class, () -> review(clue.id(), "CONFIRMED", null));
    }

    private void verifyChangeResolution(Long id, RuleEngineSnapshot original) {
        review(id, "RESOLVED", TARGET);
        PolicyChangeDetail resolved = observations.getDetail(id);
        Assertions.assertEquals(TARGET, resolved.change().resolvedVersion());
        Assertions.assertEquals(original.getSnapshotHash(), resolved.change().snapshotHash());
        Assertions.assertEquals("RESOLVED", resolved.change().reviewStatus());
        Assertions.assertThrows(ApiRuntimeException.class, () -> review(id, "RESOLVED", TARGET));
    }

    private CompliancePolicySourceEntity findSource(String code) {
        return monitor.listPolicySources().stream().filter(item -> item.getSourceCode().equals(code)).findFirst().orElseThrow();
    }

    private PolicyCheck record(CompliancePolicySourceEntity source, String text) {
        PolicyFetch fetch = new PolicyFetch(200, source.getSourceUrl(), text, null);
        return workflow.saveObservation(source, fetch, manager.getSnapshot());
    }

    private void review(Long id, String status, String version) {
        transactions.executeWithoutResult(tx -> workflow.review(id, status, "人工核对和回归记录", version, 1L));
    }

    private void freezeAndVerify(String active) {
        jdbc.update("update compliance_policy_clause set title = '回归测试' where clause_code = 'APPLE_511V'");
        transactions.executeWithoutResult(tx -> publisher.createDraft(TARGET, "测试义务变更"));
        jdbc.update("update compliance_policy_clause set title = '再次变化' where clause_code = 'APPLE_511V'");
        Assertions.assertEquals(1, publisher.compare(TARGET).differences().size());
        Assertions.assertThrows(ApiRuntimeException.class, () -> manager.readPublished(TARGET));
        ReleaseTransition illegal = new ReleaseTransition(0, active, 0, "PUBLISHED", null, null);
        Assertions.assertFalse(attempt(illegal));
        ReleaseTransition review = new ReleaseTransition(0, active, 0, "VERIFIED", "政策回归", null);
        Assertions.assertTrue(attempt(review));
        Assertions.assertFalse(attempt(review));
        Assertions.assertEquals(active, manager.reload().active().getReleaseVersion());
    }

    private void verifyFailedTransaction(ReleaseTransition publish, String active) {
        int events = releases.listEvents().size();
        jdbc.execute("alter table compliance_rule_release add constraint reject_activation "
                + "check (release_status <> 'PUBLISHED' or release_version <> '2099.1')");
        Assertions.assertThrows(DataAccessException.class, () -> attempt(publish));
        Assertions.assertEquals(events, releases.listEvents().size());
        Assertions.assertEquals(active, manager.reload().active().getReleaseVersion());
        jdbc.execute("alter table compliance_rule_release drop constraint reject_activation");
    }

    private void verifyConcurrentPublish(ReleaseTransition publish) throws Exception {
        try (ExecutorService workers = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<Boolean> first = workers.submit(() -> attempt(publish));
            Future<Boolean> second = workers.submit(() -> attempt(publish));
            Assertions.assertNotEquals(first.get(), second.get());
        }
    }

    private boolean attempt(ReleaseTransition request) {
        try {
            transactions.executeWithoutResult(tx -> publisher.changeStatus(TARGET, request));
            return true;
        } catch (ApiRuntimeException ex) {
            return false;
        }
    }

    /** 回滚后重新封存，排期不能提前发布，也不能用旧页面误撤销重建的排期。 */
    private void verifySchedule(String active) {
        String name = "2099.2";
        transactions.executeWithoutResult(tx -> publisher.createDraft(name, "排期验证"));
        ReleaseTransition review = new ReleaseTransition(0, active, 2, "VERIFIED", "排期回归", null);
        transactions.executeWithoutResult(tx -> publisher.changeStatus(name, review));
        Instant future = Instant.now().plusSeconds(600);
        ReleaseTransition schedule = new ReleaseTransition(1, active, 2, "SCHEDULED", null, future);
        transactions.executeWithoutResult(tx -> publisher.changeStatus(name, schedule));
        transactions.executeWithoutResult(tx -> publisher.activateDue());
        Assertions.assertEquals(active, manager.reload().active().getReleaseVersion());
        ReleaseTransition cancel = new ReleaseTransition(2, active, 2, "VERIFIED", null, null);
        cancelSchedule(name, cancel);
        ReleaseTransition reschedule = new ReleaseTransition(3, active, 2, "SCHEDULED", null, future);
        transactions.executeWithoutResult(tx -> publisher.changeStatus(name, reschedule));
        Assertions.assertThrows(ApiRuntimeException.class, () -> cancelSchedule(name, cancel));
        // 在隔离数据库模拟到期，无需等待真实时钟或启动调度线程。
        jdbc.update("update compliance_rule_release set scheduled_at = current_timestamp where release_version = ?", name);
        transactions.executeWithoutResult(tx -> publisher.activateDue());
        transactions.executeWithoutResult(tx -> publisher.activateDue());
        node.tick();
        Assertions.assertEquals(name, manager.getSnapshot().getReleaseVersion());
        Assertions.assertEquals(5, releases.requireVersion(name).getVersion());
    }

    private void cancelSchedule(String name, ReleaseTransition cancel) {
        transactions.executeWithoutResult(tx -> publisher.changeStatus(name, cancel));
    }

    private void verifyRollback(RuleEngineSnapshot original) {
        String name = original.getReleaseVersion();
        String hash = original.getSnapshotHash();
        Assertions.assertEquals(hash, manager.readPublished(name).getSnapshotHash());
        Assertions.assertThrows(DataAccessException.class,
                () -> jdbc.update("update compliance_rule_release set snapshot_json = '{}'"));
        ReleaseTransition rollback = new ReleaseTransition(1, TARGET, 2, "PUBLISHED", null, null);
        transactions.executeWithoutResult(tx -> publisher.changeStatus(name, rollback));
        node.tick();
        Assertions.assertEquals(hash, manager.getSnapshot().getSnapshotHash());
        RuleEngineSnapshot previous = manager.readPublished(TARGET);
        Assertions.assertTrue(previous.getPolicies().clauseList().stream()
                .anyMatch(item -> item.title().equals("回归测试")));
        Assertions.assertFalse(previous.getPolicies().clauseList().stream()
                .anyMatch(item -> item.title().equals("再次变化")));
    }
}
