package org.etd.compliance.engine.core;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.constant.ReleaseSection;
import org.etd.compliance.engine.entity.ComplianceRuleReleaseEntity;
import org.etd.compliance.engine.model.ReleaseComparison;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.model.RuleValidationResult;
import org.etd.framework.common.core.exception.ApiRuntimeException;
import org.springframework.stereotype.Component;

/** 按稳定主键比较冻结行，避免排序变化或工作表改动污染审核结果。 */
@Component
@RequiredArgsConstructor
public class RuleReleaseComparison {
    private final ObjectMapper mapper;
    private final RuleConfigurationValidator validator;

    /** 比对两个已验摘要的封存，返回实际数量和逐项差异。 */
    public ReleaseComparison compare(ComplianceRuleReleaseEntity baseline, ComplianceRuleReleaseEntity target,
            RuleEngineSnapshot snapshot) {
        JsonNode before = read(baseline);
        JsonNode after = read(target);
        List<ReleaseComparison.Difference> differences = new ArrayList<>();
        for (ReleaseSection section : ReleaseSection.values()) {
            compareSection(before, after, section, differences);
        }
        int sdkCount = after.required(ReleaseSection.SDKS.getKey()).size();
        RuleValidationResult validation;
        if (ComplianceEngineConstant.EXECUTOR_VERSION.equals(snapshot.getExecutorVersion())) {
            validation = validator.validate(snapshot);
        } else {
            validation = new RuleValidationResult(target.getReleaseVersion(), snapshot.getRules().size());
            validation.reject(target.getReleaseVersion(), "executorVersion", "执行器不同，仅供历史对比，禁止激活");
        }
        return new ReleaseComparison(baseline.getReleaseVersion(), target.getReleaseVersion(),
                snapshot.getRules().size(), sdkCount, snapshot.getTrademarks().size(),
                snapshot.getPolicies().checkpointList().size(), differences, validation);
    }

    private JsonNode read(ComplianceRuleReleaseEntity row) {
        try {
            return mapper.readTree(row.getSnapshotJson());
        } catch (JsonProcessingException ex) {
            throw new ApiRuntimeException("快照解析失败");
        }
    }

    private void compareSection(JsonNode before, JsonNode after, ReleaseSection section,
            List<ReleaseComparison.Difference> changes) {
        Map<String, JsonNode> previous = new LinkedHashMap<>();
        for (JsonNode row : before.path(section.getKey())) {
            previous.put(row.required(ReleaseSection.ROW_ID).asText(), row);
        }
        for (JsonNode row : after.path(section.getKey())) {
            JsonNode old = previous.remove(row.required(ReleaseSection.ROW_ID).asText());
            if (!row.equals(old)) {
                String value = old == null ? null : old.toPrettyString();
                String code = row.required(section.getCodeField()).asText();
                ReleaseComparison.Difference item = new ReleaseComparison.Difference(section.getTitle(), code,
                        value, row.toPrettyString());
                changes.add(item);
            }
        }
        for (JsonNode row : previous.values()) {
            String code = row.required(section.getCodeField()).asText();
            ReleaseComparison.Difference item = new ReleaseComparison.Difference(section.getTitle(), code,
                    row.toPrettyString(), null);
            changes.add(item);
        }
    }
}
