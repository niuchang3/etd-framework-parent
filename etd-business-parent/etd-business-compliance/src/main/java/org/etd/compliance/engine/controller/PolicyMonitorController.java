package org.etd.compliance.engine.controller;

import com.etd.framework.starter.client.core.permission.annotation.Permission;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.etd.common.permission.constant.CompliancePermissionCode;
import org.etd.compliance.engine.biz.PolicyMonitorBizService;
import org.etd.compliance.engine.controller.dto.PolicyReviewDTO;
import org.etd.compliance.engine.entity.CompliancePolicySourceEntity;
import org.etd.compliance.engine.model.PolicyChange;
import org.etd.compliance.engine.model.PolicyChangeDetail;
import org.etd.compliance.engine.model.PolicyCheck;
import org.etd.compliance.engine.model.PolicyRecheck;
import org.etd.compliance.engine.service.ComplianceScanService;
import org.etd.compliance.engine.service.PolicyObservationService;
import org.etd.compliance.engine.service.PolicySourceMonitorService;
import org.etd.framework.common.core.context.model.RequestContext;
import org.etd.framework.common.core.exception.ApiRuntimeException;
import org.etd.framework.common.core.model.ResultModel;
import org.etd.framework.common.core.user.UserDetails;
import org.etd.framework.starter.log.annotation.AutoLog;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 复用政策库读写权限，复核不授予发布权限。 */
@RestController
@RequiredArgsConstructor
@Permission(CompliancePermissionCode.COMPLIANCE_ENGINE)
@RequestMapping("/v1/compliance/policy-sources")
public class PolicyMonitorController {
    private final PolicySourceMonitorService monitor;
    private final PolicyMonitorBizService workflow;
    private final ComplianceScanService scans;
    private final PolicyObservationService observations;

    /** @return 有效且已授权巡检的来源及最近检查结果 */
    @AutoLog("查询政策及辅助巡检源")
    @GetMapping
    public ResultModel<List<CompliancePolicySourceEntity>> listPolicySources() {
        List<CompliancePolicySourceEntity> rows = monitor.listPolicySources();
        return ResultModel.success(rows);
    }

    /** @return 每个授权来源的基线、变化或失败结果 */
    @AutoLog("巡检政策及辅助来源")
    @PostMapping("/check")
    public ResultModel<List<PolicyCheck>> checkPolicySources() {
        List<PolicyCheck> results = workflow.checkAllSources();
        return ResultModel.success(results);
    }

    /** @return 按来源、人工状态、上一批末尾序号过滤的变更，最新优先 */
    @AutoLog("查询政策变更及复核记录")
    @GetMapping("/changes")
    public ResultModel<List<PolicyChange>> listChanges(@RequestParam(required = false) String code,
            @RequestParam(required = false) String status, @RequestParam(required = false) Long before) {
        List<PolicyChange> rows = observations.listChanges(code, status, before);
        return ResultModel.success(rows);
    }

    /** @return 指定变化的前后证据和当时的候选清单，缺失时拒绝读取 */
    @AutoLog("查询政策正文差异与影响")
    @GetMapping("/changes/{id}")
    public ResultModel<PolicyChangeDetail> getChange(@PathVariable Long id) {
        PolicyChangeDetail detail = observations.getDetail(id);
        return ResultModel.success(detail);
    }

    /** @return 结案后按历史序号倒序读取的待复查构建，不提供原始证据 */
    @AutoLog("查询政策修订后的待复查构建")
    @GetMapping("/changes/{id}/rechecks")
    public ResultModel<List<PolicyRecheck>> listRechecks(@PathVariable Long id,
            @RequestParam(required = false) Long before) {
        List<PolicyRecheck> rows = scans.listPolicyRechecks(id, before);
        return ResultModel.success(rows);
    }

    /** @return 当前用户的人工裁决是否成功，重复或非法处置抛出业务异常 */
    @AutoLog("复核政策变化或关联已发布修订")
    @PostMapping("/changes/{id}/review")
    public ResultModel<Boolean> review(@PathVariable Long id, @Valid @RequestBody PolicyReviewDTO input) {
        UserDetails user = RequestContext.getUser();
        if (user == null) {
            throw new ApiRuntimeException("缺少复核人");
        }
        workflow.review(id, input.status(), input.note(), input.releaseVersion(), user.getId());
        return ResultModel.success(true);
    }
}
