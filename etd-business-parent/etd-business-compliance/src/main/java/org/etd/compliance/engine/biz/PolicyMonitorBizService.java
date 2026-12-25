package org.etd.compliance.engine.biz;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.etd.compliance.engine.constant.PolicyReviewStatus;
import org.etd.compliance.engine.constant.RuleReleaseStatus;
import org.etd.compliance.engine.core.RuleEngineSnapshotManager;
import org.etd.compliance.engine.core.RuleSnapshotLoader;
import org.etd.compliance.engine.entity.CompliancePolicySourceEntity;
import org.etd.compliance.engine.entity.ComplianceRuleReleaseEntity;
import org.etd.compliance.engine.model.PolicyChange;
import org.etd.compliance.engine.model.PolicyCheck;
import org.etd.compliance.engine.model.PolicyFetch;
import org.etd.compliance.engine.model.PolicyObservation;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.service.PolicyObservationService;
import org.etd.compliance.engine.service.PolicySourceMonitorService;
import org.etd.compliance.engine.service.RuleReleaseService;
import org.etd.framework.common.core.exception.ApiRuntimeException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** 定时和手动巡检走同一流程，不具备发布或修改工作目录的能力。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PolicyMonitorBizService {
    private final PolicySourceMonitorService monitor;
    private final PolicyObservationService observations;
    private final RuleEngineSnapshotManager manager;
    private final RuleReleaseService releases;
    private final TransactionTemplate transactions;

    /** 每日凌晨四点巡检授权来源。 */
    @Scheduled(cron = "0 0 4 * * ?")
    public void scheduledCheckAllSources() {
        List<PolicyCheck> results = checkAllSources();
        long changed = results.stream().filter(PolicyCheck::changed).count();
        long failed = results.stream().filter(item -> item.errorMessage() != null).count();
        log.info("政策巡检完成，共 {} 项，变化 {} 项，异常 {} 项", results.size(), changed, failed);
    }

    /** 批次固定同一个生效快照，单个存档失败只回滚当前来源。 */
    public List<PolicyCheck> checkAllSources() {
        RuleEngineSnapshot snapshot = manager.getSnapshot();
        List<CompliancePolicySourceEntity> sources = monitor.listPolicySources();
        List<PolicyFetch> outcomes = monitor.fetchSourceList(sources);
        List<PolicyCheck> results = new ArrayList<>();
        for (int i = 0; i < sources.size(); i++) {
            CompliancePolicySourceEntity source = sources.get(i);
            PolicyFetch fetch = outcomes.get(i);
            try {
                PolicyCheck result = saveObservation(source, fetch, snapshot);
                results.add(result);
            } catch (RuntimeException ex) {
                log.error("政策巡检存档失败，来源 {}，异常类型 {}", source.getSourceCode(), ex.getClass().getSimpleName());
                PolicyCheck failure = failure(source, fetch, "存档失败，请重试");
                results.add(failure);
            }
        }
        return results;
    }

    /** 仅内部采样入口，正文和快照不得由请求传入。 */
    public PolicyCheck saveObservation(CompliancePolicySourceEntity source, PolicyFetch fetch, RuleEngineSnapshot snapshot) {
        return transactions.execute(tx -> recordObservation(source, fetch, snapshot));
    }

    private PolicyCheck recordObservation(CompliancePolicySourceEntity source, PolicyFetch fetch, RuleEngineSnapshot snapshot) {
        Instant now = Instant.now();
        boolean valid = fetch.error() == null;
        PolicyObservation last = valid ? observations.findBaseline(source) : null;
        String previous = last == null ? null : last.contentHash();
        String hash = valid ? RuleSnapshotLoader.digest(fetch.text()) : null;
        boolean changed = last != null && !last.contentHash().equals(hash);
        boolean baseline = valid && last == null;
        PolicyCheck result = new PolicyCheck(source.getSourceCode(), source.getPlatform(), source.getSourceUrl(),
                fetch.status(), changed, baseline, previous, hash, now, fetch.error());
        if (!monitor.updateResult(source, fetch, result)) {
            return failure(source, fetch, "来源或巡检修订已变化，未写入本次结果");
        }
        if (baseline || changed) {
            observations.append(source, last, fetch, hash, now, snapshot);
        }
        return result;
    }

    private PolicyCheck failure(CompliancePolicySourceEntity source, PolicyFetch fetch, String message) {
        return new PolicyCheck(source.getSourceCode(), source.getPlatform(), source.getSourceUrl(), fetch.status(),
                false, false, source.getLastContentHash(), null, Instant.now(), message);
    }

    /** 人工裁决。只允许绑定复核后重新封存、已通过核实且正在生效的修订。 */
    @Transactional
    public void review(Long id, String status, String note, String version, Long actor) {
        if (actor == null || note == null || note.isBlank()) {
            throw new ApiRuntimeException("缺少复核人或复核依据");
        }
        if (!PolicyReviewStatus.RESOLVED.getCode().equals(status)) {
            if (version != null) {
                throw new ApiRuntimeException("仅结案时可关联发布版本");
            }
            observations.review(id, status, actor, note.strip());
            return;
        }
        releases.lockVersions();
        PolicyChange change = observations.requireChange(id);
        ComplianceRuleReleaseEntity active = releases.findByStatus(RuleReleaseStatus.PUBLISHED);
        if (!PolicyReviewStatus.CONFIRMED.getCode().equals(change.reviewStatus()) || active == null
                || !active.getReleaseVersion().equals(version) || change.snapshotHash().equals(active.getSnapshotHash())
                || !active.getCreateTime().isAfter(change.reviewedAt()) || active.getPublishedAt() == null
                || active.getVerificationRef() == null || active.getVerificationRef().isBlank()) {
            throw new ApiRuntimeException("请关联复核后重新封存、核实且已生效的修订版本");
        }
        observations.resolve(id, version, actor, note.strip());
    }
}
