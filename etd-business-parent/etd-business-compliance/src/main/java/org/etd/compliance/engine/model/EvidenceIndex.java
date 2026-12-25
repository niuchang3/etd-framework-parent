package org.etd.compliance.engine.model;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.IntNode;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import lombok.Getter;
import org.etd.compliance.engine.constant.CollectionStatus;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.constant.EvidenceCode;
import org.etd.compliance.engine.constant.EvidenceSource;
import org.etd.compliance.engine.converter.EvidenceConverter;

/** 每次扫描独立的证据索引。保留全部观测，只有本次构建参与状态归并。 */
@Getter
public final class EvidenceIndex {

    /** 某个工程文件完整不等于已经检查整包。可以使用检出结果，不能凭未命中排除其他渠道。 */
    public boolean hasScopedDependencies() {
        boolean scoped = false;
        for (ScanEvidence item : observations) {
            if (!item.currentBuild() || item.evidenceCode() != EvidenceCode.RAW_DEPENDENCIES
                    || item.collectionStatus() != CollectionStatus.COMPLETE) {
                continue;
            }
            if (item.sourceType() == EvidenceSource.BINARY) {
                return false;
            }
            if (item.sourceType() == EvidenceSource.PROJECT_CONFIG) {
                scoped = true;
            }
        }
        return scoped;
    }

    /** 输入模式本身不能证明已检查二进制文件，须有当前构建的完整且无冲突的实际观测。 */
    public boolean hasCompleteBinary(EvidenceCode field) {
        if (status(field) != CollectionStatus.COMPLETE) {
            return false;
        }
        for (ScanEvidence item : observations) {
            if (item.currentBuild() && item.evidenceCode() == field && item.sourceType() == EvidenceSource.BINARY
                    && item.collectionStatus() == CollectionStatus.COMPLETE) {
                return true;
            }
        }
        return false;
    }

    /** 采集完整但标识不能唯一归属时，不能按未集成处理。 */
    private boolean ambiguousDependencies;

    /** 仅由本次模块识别设置，不接受外部填报。 */
    public void markAmbiguousDependencies() {
        ambiguousDependencies = true;
    }

    private final List<ScanEvidence> observations = new ArrayList<>();
    private final Map<EvidenceCode, CollectionStatus> states = new EnumMap<>(EvidenceCode.class);

    public EvidenceIndex() {
        for (EvidenceCode field : EvidenceCode.values()) {
            states.put(field, CollectionStatus.NOT_COLLECTED);
        }
    }

    /** 报告按敏感性裁剪原始值，历史仅保留数值、开关及集合规模。 */
    public List<ScanEvidence> getReportEvidence() {
        return project(false);
    }

    /** 避免在历史列表或快照中保存用户文案、联系方式和网址参数。 */
    public Map<String, Object> getHistorySnapshot() {
        List<ScanEvidence> safe = project(true);
        return Map.of("evidenceProtocolVersion", ComplianceEngineConstant.EVIDENCE_PROTOCOL_VERSION,
                "observations", safe, "states", states);
    }

    private List<ScanEvidence> project(boolean history) {
        List<ScanEvidence> result = new ArrayList<>();
        for (ScanEvidence item : observations) {
            JsonNode value = visibleValue(item, history);
            ScanEvidence safe = EvidenceConverter.INSTANCE.project(item, value);
            result.add(safe);
        }
        return result;
    }

    private JsonNode visibleValue(ScanEvidence item, boolean history) {
        JsonNode value = item.value();
        if (value == null || value.isNumber() || value.isBoolean()) {
            return value;
        }
        if (history) {
            return value.isContainerNode() ? IntNode.valueOf(value.size()) : null;
        }
        return switch (item.evidenceCode()) {
            case DEVELOPER_CONTACT_EMAIL, AD_MOB_APP_ID, DEVELOPER_DOMAIN, PRIVACY_POLICY_URL,
                    SUPPORT_URL, AD_LANDING_PAGE_URL, DEV_ENDPOINTS, MANIFEST_KEYS -> null;
            default -> value;
        };
    }

    /** 没有本次构建的观测时明确标记为未采集。 */
    public CollectionStatus status(EvidenceCode code) {
        return states.getOrDefault(code, CollectionStatus.NOT_COLLECTED);
    }

    /** 以证据字段为单位记录可判断程度。 */
    public void resolve(EvidenceCode code, CollectionStatus state) {
        states.put(code, state);
    }
}
