package org.etd.compliance.engine.biz;

import java.time.Instant;
import org.etd.compliance.engine.core.RuleReleaseComparison;
import org.etd.compliance.engine.model.ReleaseComparison;
import org.springframework.transaction.annotation.Isolation;
import lombok.RequiredArgsConstructor;
import org.etd.compliance.engine.constant.RuleReleaseStatus;
import org.etd.compliance.engine.core.RuleConfigurationValidator;
import org.etd.compliance.engine.entity.ComplianceRuleReleaseEntity;
import org.etd.compliance.engine.model.ReleaseTransition;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.model.RuleValidationResult;
import org.etd.compliance.engine.service.RuleReleaseService;
import org.etd.framework.common.core.exception.ApiRuntimeException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 负责封存、审核、发布与回滚的事务边界。数据库提交前绝不修改正在扫描的内存快照。 */
@Service
@RequiredArgsConstructor
public class RuleReleaseBizService {
    private final RuleReleaseService releases;
    private final RuleConfigurationValidator validator;
    private final RuleReleaseComparison comparison;

    /** 一致性读取数据库生效版本和被审核版本，审核不能改变节点状态。 */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ReleaseComparison compare(String name) {
        ComplianceRuleReleaseEntity current = releases.findByStatus(RuleReleaseStatus.PUBLISHED);
        ComplianceRuleReleaseEntity active = releases.requireVersion(current.getReleaseVersion());
        ComplianceRuleReleaseEntity target = releases.requireVersion(name);
        releases.decode(active, false);
        RuleEngineSnapshot snapshot = releases.decode(target, false);
        return comparison.compare(active, target, snapshot);
    }

    /** 单次捕获工作目录，校验通过才允许创建不可修改的草稿。 */
    @Transactional
    public void createDraft(String name, String reason) {
        releases.lockVersions();
        ComplianceRuleReleaseEntity draft = releases.capture(name, reason);
        validate(draft);
        releases.insertDraft(draft);
    }

    /** 人工操作绑定目标修订和当前生效修订，防止并发覆盖或回滚后的旧页面重放。 */
    @Transactional
    public void changeStatus(String name, ReleaseTransition request) {
        releases.lockVersions();
        ComplianceRuleReleaseEntity active = releases.findByStatus(RuleReleaseStatus.PUBLISHED);
        ComplianceRuleReleaseEntity row = releases.requireVersion(name);
        if (active == null || !active.getReleaseVersion().equals(request.activeVersion())
                || active.getVersion() != request.activeRevision() || row.getVersion() != request.revision()) {
            throw new ApiRuntimeException("发布状态已变化，请刷新后重新确认");
        }
        String target = request.targetStatus();
        if (RuleReleaseStatus.VERIFIED.matches(target)) {
            verifyOrCancel(row, request);
            return;
        }
        if (releases.findByStatus(RuleReleaseStatus.SCHEDULED) != null) {
            throw new ApiRuntimeException("已有待生效排期，请先撤销排期");
        }
        if (RuleReleaseStatus.SCHEDULED.matches(target)) {
            schedule(row, request.scheduledAt());
        } else if (RuleReleaseStatus.PUBLISHED.matches(target) && request.scheduledAt() == null
                && (RuleReleaseStatus.VERIFIED.matches(row.getReleaseStatus())
                || RuleReleaseStatus.RETIRED.matches(row.getReleaseStatus()))) {
            activate(active, row);
        } else {
            throw new ApiRuntimeException("当前状态不允许执行该操作");
        }
    }

    private void verifyOrCancel(ComplianceRuleReleaseEntity row, ReleaseTransition request) {
        if (RuleReleaseStatus.DRAFT.matches(row.getReleaseStatus())) {
            if (request.verificationRef() == null || request.verificationRef().isBlank()) {
                throw new ApiRuntimeException("请填写政策核实及回归测试记录");
            }
            validate(row);
            row.setVerificationRef(request.verificationRef().strip());
        } else if (!RuleReleaseStatus.SCHEDULED.matches(row.getReleaseStatus())) {
            throw new ApiRuntimeException("仅草稿可核实，仅已排期版本可撤销排期");
        }
        releases.transition(row, RuleReleaseStatus.VERIFIED, null);
    }

    private void schedule(ComplianceRuleReleaseEntity row, Instant time) {
        if (!RuleReleaseStatus.VERIFIED.matches(row.getReleaseStatus()) || time == null || !time.isAfter(Instant.now())) {
            throw new ApiRuntimeException("仅已核实版本可排期，生效时间必须晚于当前时间");
        }
        validate(row);
        releases.transition(row, RuleReleaseStatus.SCHEDULED, time);
    }

    /** 多节点同时触发时，在锁内重新判断是否仍有到期任务。 */
    @Transactional
    public void activateDue() {
        releases.lockVersions();
        ComplianceRuleReleaseEntity scheduled = releases.findByStatus(RuleReleaseStatus.SCHEDULED);
        if (scheduled == null || scheduled.getScheduledAt().isAfter(Instant.now())) {
            return;
        }
        ComplianceRuleReleaseEntity row = releases.requireVersion(scheduled.getReleaseVersion());
        ComplianceRuleReleaseEntity active = releases.findByStatus(RuleReleaseStatus.PUBLISHED);
        activate(active, row);
    }

    private void activate(ComplianceRuleReleaseEntity active, ComplianceRuleReleaseEntity row) {
        if (active == null || row.getVerificationRef() == null || row.getVerificationRef().isBlank()) {
            throw new ApiRuntimeException("缺少当前版本或目标版本的审核记录");
        }
        validate(row);
        releases.transition(active, RuleReleaseStatus.RETIRED, null);
        releases.transition(row, RuleReleaseStatus.PUBLISHED, null);
    }

    private void validate(ComplianceRuleReleaseEntity row) {
        RuleEngineSnapshot snapshot = releases.decode(row, true);
        RuleValidationResult result = validator.validate(snapshot);
        if (!result.isValid()) {
            RuleValidationResult.Issue first = result.getErrors().getFirst();
            throw new ApiRuntimeException("版本校验失败 " + first.ruleCode() + " " + first.field() + " " + first.message());
        }
    }
}
