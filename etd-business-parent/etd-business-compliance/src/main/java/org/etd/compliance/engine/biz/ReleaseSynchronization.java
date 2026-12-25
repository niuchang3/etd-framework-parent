package org.etd.compliance.engine.biz;

import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.etd.compliance.engine.constant.RuleReleaseStatus;
import org.etd.compliance.engine.core.RuleEngineSnapshotManager;
import org.etd.compliance.engine.entity.ComplianceRuleReleaseEntity;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.service.RuleReleaseService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 各实例独立核对已提交的生效指针。禁止在发布事务中先替换本地快照。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReleaseSynchronization {
    private final RuleReleaseService releases;
    private final RuleReleaseBizService publisher;
    private final RuleEngineSnapshotManager manager;

    /** 每十五秒检查到期排期；事务失败不影响其他节点已提交版本的同步。 */
    @Scheduled(fixedDelay = 15000)
    public void tick() {
        try {
            ComplianceRuleReleaseEntity pending = releases.findByStatus(RuleReleaseStatus.SCHEDULED);
            if (pending != null && !pending.getScheduledAt().isAfter(Instant.now())) {
                publisher.activateDue();
            }
        } finally {
            synchronizeNode();
        }
    }

    /** 手动操作返回前尝试同步本节点；失败留用原快照，下个轮询周期重试。 */
    public void synchronizeNode() {
        ComplianceRuleReleaseEntity active = releases.findByStatus(RuleReleaseStatus.PUBLISHED);
        RuleEngineSnapshot local = manager.getSnapshot();
        if (active == null || local.getReleaseVersion().equals(active.getReleaseVersion())
                && local.getSnapshotHash().equals(active.getSnapshotHash())) {
            return;
        }
        RuleEngineSnapshotManager.Inspection inspection = manager.reload();
        if (!inspection.applied()) {
            log.error("版本 {} 节点同步被拒，保留 {}，原因 {}", active.getReleaseVersion(),
                    local.getReleaseVersion(), inspection.validation().getErrors());
        }
    }
}
