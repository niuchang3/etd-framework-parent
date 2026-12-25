package org.etd.compliance.engine.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.constant.RuleReleaseStatus;
import org.etd.compliance.engine.core.RuleLoadException;
import org.etd.compliance.engine.core.RuleSnapshotLoader;
import org.etd.compliance.engine.entity.ComplianceRuleReleaseEntity;
import org.etd.compliance.engine.mapper.ComplianceRuleReleaseMapper;
import org.etd.compliance.engine.model.ReleaseEvent;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.framework.common.core.constants.BasicConstant;
import org.etd.framework.common.core.context.model.RequestContext;
import org.etd.framework.common.core.exception.ApiRuntimeException;
import org.etd.framework.common.core.user.UserDetails;
import org.springframework.stereotype.Service;

/** 封存和版本元数据的单一访问入口，只有按版本读取才会加载完整正文。 */
@Service
@RequiredArgsConstructor
public class RuleReleaseService {
    private final ComplianceRuleReleaseMapper mapper;
    private final RuleSnapshotLoader loader;

    /** 按创建时间返回发布记录，不包含快照正文。 */
    public List<ComplianceRuleReleaseEntity> listVersions() {
        LambdaQueryWrapper<ComplianceRuleReleaseEntity> query = enabled();
        query.orderByDesc(ComplianceRuleReleaseEntity::getCreateTime);
        return mapper.selectList(query);
    }

    /** 最近的生命周期事件，含回滚和排期撤销。 */
    public List<ReleaseEvent> listEvents() {
        return mapper.selectEventList();
    }

    private LambdaQueryWrapper<ComplianceRuleReleaseEntity> enabled() {
        LambdaQueryWrapper<ComplianceRuleReleaseEntity> query = new LambdaQueryWrapper<>();
        query.eq(ComplianceRuleReleaseEntity::getDataStatus, BasicConstant.DataStatus.ENABLED_CODE);
        return query;
    }

    /** 只读状态元数据，数据库唯一索引保证至多一个生效版本和一个排期。 */
    public ComplianceRuleReleaseEntity findByStatus(RuleReleaseStatus status) {
        LambdaQueryWrapper<ComplianceRuleReleaseEntity> query = enabled();
        query.eq(ComplianceRuleReleaseEntity::getReleaseStatus, status.getCode());
        return mapper.selectOne(query);
    }

    /** 在发布事务内先获取所有版本行锁，再读取最新状态。 */
    public void lockVersions() {
        if (mapper.lockReleaseIds().isEmpty()) {
            throw new ApiRuntimeException("缺少初始发布版本");
        }
    }

    /** 指定版本不存在时拒绝读取，不能改用当前生效版本。 */
    public ComplianceRuleReleaseEntity requireVersion(String name) {
        ComplianceRuleReleaseEntity row = mapper.selectByVersion(name);
        if (row == null) {
            throw new ApiRuntimeException("版本不存在或未保存完整快照");
        }
        return row;
    }

    /** 封存工作目录，仅供持有发布锁的流程调用，外部不能提供正文。 */
    public ComplianceRuleReleaseEntity capture(String name, String reason) {
        if (mapper.existsVersion(name)) {
            throw new ApiRuntimeException("版本号已使用，请指定新版本");
        }
        String json = mapper.capture();
        ComplianceRuleReleaseEntity row = new ComplianceRuleReleaseEntity();
        row.setReleaseVersion(name);
        row.setChangeSummary(reason.strip());
        row.setExecutorVersion(ComplianceEngineConstant.EXECUTOR_VERSION);
        row.setSnapshotJson(json);
        row.setSnapshotHash(RuleSnapshotLoader.digest(json));
        row.setReleaseStatus(RuleReleaseStatus.DRAFT.getCode());
        return row;
    }

    /** 仅在摘要和运行时契约都匹配时返回可执行快照。 */
    public RuleEngineSnapshot decode(ComplianceRuleReleaseEntity row, boolean execute) {
        try {
            return loader.decode(row, execute);
        } catch (RuleLoadException ex) {
            throw new ApiRuntimeException(ex.getMessage());
        }
    }

    /** 写入通过校验的草稿，不覆盖已有版本。 */
    public void insertDraft(ComplianceRuleReleaseEntity row) {
        if (mapper.insert(row) != 1) {
            throw new ApiRuntimeException("规则封存失败");
        }
    }

    /** 状态和流水由同一事务提交，执行器及正文只读。 */
    public void transition(ComplianceRuleReleaseEntity row, RuleReleaseStatus status, Instant scheduledAt) {
        row.setReleaseStatus(status.getCode());
        row.setScheduledAt(scheduledAt);
        if (status == RuleReleaseStatus.PUBLISHED) {
            row.setPublishedAt(Instant.now());
        }
        UserDetails operator = RequestContext.getUser();
        row.setUpdateBy(operator == null ? null : operator.getId());
        if (mapper.updateLifecycle(row) != 1) {
            throw new ApiRuntimeException("版本已变化，请刷新后重试");
        }
    }
}
