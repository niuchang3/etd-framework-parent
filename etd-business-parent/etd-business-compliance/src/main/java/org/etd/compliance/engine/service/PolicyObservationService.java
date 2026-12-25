package org.etd.compliance.engine.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.etd.compliance.engine.constant.PolicyReviewStatus;
import org.etd.compliance.engine.core.PolicyDifference;
import org.etd.compliance.engine.core.PolicyImpactAnalyzer;
import org.etd.compliance.engine.entity.CompliancePolicySourceEntity;
import org.etd.compliance.engine.mapper.PolicyObservationMapper;
import org.etd.compliance.engine.model.PolicyChange;
import org.etd.compliance.engine.model.PolicyChangeDetail;
import org.etd.compliance.engine.model.PolicyEvidence;
import org.etd.compliance.engine.model.PolicyFetch;
import org.etd.compliance.engine.model.PolicyImpact;
import org.etd.compliance.engine.model.PolicyObservation;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.framework.common.core.exception.ApiRuntimeException;
import org.springframework.stereotype.Service;

/** 按来源保存正文和冻结的候选影响，复核记录与后续发布记录互不覆盖。 */
@Service
@RequiredArgsConstructor
public class PolicyObservationService {
    /** 每次最多读取的摘要数，正文仅在打开详情时返回。 */
    private static final int PAGE_SIZE = 50;
    private final PolicyObservationMapper mapper;
    private final ObjectMapper json;

    /** 同一来源换址或改变官方属性后重新建立基线。 */
    public PolicyObservation findBaseline(CompliancePolicySourceEntity source) {
        PolicyObservation last = mapper.selectLatest(source.getSourceCode());
        if (last == null || !last.sourceUrl().equals(source.getSourceUrl()) || last.official() != source.getOfficial()) {
            return null;
        }
        return last;
    }

    /** 在来源更新事务内追加有效采样，辅助线索不生成任务。 */
    public void append(CompliancePolicySourceEntity source, PolicyObservation last, PolicyFetch fetch,
            String hash, Instant now, RuleEngineSnapshot snapshot) {
        String status = null;
        String impact = null;
        if (last != null && source.getOfficial()) {
            PolicyDifference diff = PolicyDifference.compare(last.contentText(), fetch.text());
            PolicyImpact analysis = PolicyImpactAnalyzer.analyze(snapshot, source.getSourceCode(), source.getSourceUrl(), diff);
            impact = encode(analysis);
            status = PolicyReviewStatus.PENDING.getCode();
        }
        PolicyObservation row = new PolicyObservation(null, source.getSourceCode(), source.getSourceName(),
                source.getOfficial(), source.getSourceUrl(), fetch.url(), now, last == null ? null : last.id(),
                hash, fetch.text(), snapshot.getReleaseVersion(), snapshot.getSnapshotHash(), impact, status);
        if (mapper.insertObservation(row) != 1) {
            throw new ApiRuntimeException("巡检存档写入失败");
        }
    }

    /** 查询变更，游标为上一批最后一条存档序号。 */
    public List<PolicyChange> listChanges(String code, String status, Long before) {
        return mapper.selectChangeList(code, status, before, PAGE_SIZE);
    }

    /** 基线没有变化，不允许复核。 */
    public PolicyChange requireChange(Long id) {
        PolicyChange change = mapper.selectChange(id);
        if (change == null) {
            throw new ApiRuntimeException("政策变化不存在");
        }
        return change;
    }

    /** 查询完整证据，禁止用新的目录重算历史影响。 */
    public PolicyChangeDetail getDetail(Long id) {
        PolicyChange change = requireChange(id);
        PolicyEvidence data = mapper.selectEvidence(id);
        if (data == null) {
            throw new ApiRuntimeException("政策变化缺少前序存档");
        }
        PolicyDifference diff = PolicyDifference.compare(data.previousText(), data.currentText());
        PolicyImpact impact = decode(data.impactJson());
        return new PolicyChangeDetail(change, data.previousHash(), data.previousText(), data.currentText(), diff, impact);
    }

    /** 待复核只能确认影响或确认无需修订，禁止重复操作。 */
    public void review(Long id, String status, Long actor, String note) {
        if (!PolicyReviewStatus.CONFIRMED.getCode().equals(status) && !PolicyReviewStatus.DISMISSED.getCode().equals(status)) {
            throw new ApiRuntimeException("请选择有效的复核结论");
        }
        if (mapper.updateReview(id, status, actor, note) != 1) {
            throw new ApiRuntimeException("该变化不可复核或已处理，请刷新");
        }
    }

    /** 结案依据另存，保留原始审核人、时间和裁决。 */
    public void resolve(Long id, String version, Long actor, String note) {
        if (mapper.updateResolution(id, version, actor, note) != 1) {
            throw new ApiRuntimeException("该变化未确认或已经结案，请刷新");
        }
    }

    private String encode(PolicyImpact impact) {
        try {
            return json.writeValueAsString(impact);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("政策影响存档失败", ex);
        }
    }

    private PolicyImpact decode(String text) {
        try {
            return text == null ? null : json.readValue(text, PolicyImpact.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("政策影响存档损坏", ex);
        }
    }
}
