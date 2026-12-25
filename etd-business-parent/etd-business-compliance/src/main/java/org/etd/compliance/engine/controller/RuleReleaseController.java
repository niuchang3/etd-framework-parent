package org.etd.compliance.engine.controller;

import com.etd.framework.starter.client.core.permission.annotation.Permission;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.etd.common.permission.constant.CompliancePermissionCode;
import org.etd.compliance.engine.biz.ReleaseSynchronization;
import org.etd.compliance.engine.biz.RuleReleaseBizService;
import org.etd.compliance.engine.controller.dto.CreateReleaseDTO;
import org.etd.compliance.engine.controller.dto.ReleaseTransitionDTO;
import org.etd.compliance.engine.controller.vo.ReleaseBoardVO;
import org.etd.compliance.engine.controller.vo.RuleReleaseVO;
import org.etd.compliance.engine.converter.RuleReleaseConverter;
import org.etd.compliance.engine.core.RuleEngineSnapshotManager;
import org.etd.compliance.engine.entity.ComplianceRuleReleaseEntity;
import org.etd.compliance.engine.model.ReleaseComparison;
import org.etd.compliance.engine.model.ReleaseEvent;
import org.etd.compliance.engine.model.ReleaseTransition;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.service.RuleReleaseService;
import org.etd.framework.common.core.model.ResultModel;
import org.etd.framework.starter.log.annotation.AutoLog;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 独立于普通扫描权限的发布管理入口，读写权限由请求方法区分。 */
@RestController
@RequiredArgsConstructor
@Permission(CompliancePermissionCode.COMPLIANCE_RELEASE)
@RequestMapping("/v1/compliance/releases")
public class RuleReleaseController {
    private final RuleReleaseService releases;
    private final RuleReleaseBizService publisher;
    private final ReleaseSynchronization synchronization;
    private final RuleEngineSnapshotManager manager;

    /** @return 数据库发布记录、处理请求的节点版本和最近生命周期事件 */
    @AutoLog("查询规则版本与发布记录")
    @GetMapping
    public ResultModel<ReleaseBoardVO> list() {
        List<ComplianceRuleReleaseEntity> records = releases.listVersions();
        List<RuleReleaseVO> rows = RuleReleaseConverter.INSTANCE.toViewList(records);
        List<ReleaseEvent> events = releases.listEvents();
        RuleEngineSnapshot local = manager.getSnapshot();
        ReleaseBoardVO board = new ReleaseBoardVO(local.getReleaseVersion(), local.getSnapshotHash(), rows, events);
        return ResultModel.success(board);
    }

    /**
     * @param name 被审核的版本号
     * @return 与数据库生效快照的差异，版本缺失或摘要不匹配时拒绝
     */
    @AutoLog("比较规则版本内容")
    @GetMapping("/{name}/comparison")
    public ResultModel<ReleaseComparison> compare(@PathVariable String name) {
        ReleaseComparison result = publisher.compare(name);
        return ResultModel.success(result);
    }

    /**
     * @param request 新版本号和变更原因
     * @return 是否已经成功封存，禁止覆盖已有版本或保存无效目录
     */
    @AutoLog("封存规则工作目录")
    @PostMapping
    public ResultModel<Boolean> create(@Valid @RequestBody CreateReleaseDTO request) {
        publisher.createDraft(request.releaseVersion(), request.changeSummary());
        return ResultModel.success(true);
    }

    /**
     * @param name 要切换的目标版本
     * @param request 变更目标和审核时看到的修订
     * @return 是否已提交数据库变更，过期或非法变更拒绝执行
     */
    @AutoLog("核实、排期、发布或回滚规则版本")
    @PostMapping("/{name}/transition")
    public ResultModel<Boolean> transition(@PathVariable String name, @Valid @RequestBody ReleaseTransitionDTO request) {
        ReleaseTransition command = RuleReleaseConverter.INSTANCE.toTransition(request);
        publisher.changeStatus(name, command);
        synchronization.synchronizeNode();
        return ResultModel.success(true);
    }
}
