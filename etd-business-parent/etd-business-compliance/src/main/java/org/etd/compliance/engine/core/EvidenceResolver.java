package org.etd.compliance.engine.core;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.etd.compliance.engine.constant.CollectionStatus;
import org.etd.compliance.engine.constant.EvidenceCode;
import org.etd.compliance.engine.constant.EvidenceConfidence;
import org.etd.compliance.engine.constant.EvidenceScope;
import org.etd.compliance.engine.constant.EvidenceSource;
import org.etd.compliance.engine.controller.dto.EvidenceInputDTO;
import org.etd.compliance.engine.controller.dto.ScanRequestDTO;
import org.etd.compliance.engine.converter.EvidenceConverter;
import org.etd.compliance.engine.model.EvidenceIndex;
import org.etd.compliance.engine.model.ScanEvidence;
import org.etd.compliance.engine.model.ScanFacts;

/** 单次扫描的证据归并入口。先隔离构建，再按字段比较来源，全程不改写原始请求。 */
public final class EvidenceResolver {

    private static final EvidenceConverter CONVERTER = EvidenceConverter.INSTANCE;

    private EvidenceResolver() {
    }

    /** 只允许已归属本构建的事实进入评估。未传字段继续保持 null。 */
    public static ScanFacts resolve(ScanRequestDTO request) {
        EvidenceProtocol.validate(request);
        ScanFacts facts = CONVERTER.createFacts(request);
        EvidenceIndex index = facts.getEvidence();
        Map<EvidenceCode, List<ScanEvidence>> grouped = new EnumMap<>(EvidenceCode.class);
        for (EvidenceInputDTO input : request.getEvidence()) {
            boolean current = matchesBuild(input, request);
            EvidenceConfidence confidence = resolveConfidence(input);
            ScanEvidence observation = CONVERTER.toEvidence(input, current, confidence);
            index.getObservations().add(observation);
            if (current) {
                grouped.computeIfAbsent(input.evidenceCode(), key -> new ArrayList<>()).add(observation);
            }
        }
        Map<String, JsonNode> values = new HashMap<>();
        for (Map.Entry<EvidenceCode, List<ScanEvidence>> group : grouped.entrySet()) {
            resolveField(group.getKey(), group.getValue(), values, index);
        }
        CONVERTER.populateFacts(values, facts);
        return facts;
    }

    private static boolean matchesBuild(EvidenceInputDTO input, ScanRequestDTO request) {
        if (!request.getBuildIdentifier().equals(input.buildIdentifier())) {
            return false;
        }
        return input.appVersion() == null || input.appVersion().equals(request.getAppVersion());
    }

    private static EvidenceConfidence resolveConfidence(EvidenceInputDTO input) {
        if (input.collectionStatus() != CollectionStatus.COMPLETE) {
            return EvidenceConfidence.LIMITED;
        }
        return input.sourceType() == EvidenceSource.QUESTIONNAIRE
                ? EvidenceConfidence.DECLARED : EvidenceConfidence.OBSERVED;
    }

    private static void resolveField(EvidenceCode field, List<ScanEvidence> items,
            Map<String, JsonNode> values, EvidenceIndex index) {
        if (field == EvidenceCode.RAW_DEPENDENCIES && hasDifferentChannels(items)) {
            index.resolve(field, CollectionStatus.CONFLICT);
            return;
        }
        JsonNode complete = null;
        JsonNode partial = null;
        boolean failed = false;
        for (ScanEvidence item : items) {
            switch (item.collectionStatus()) {
                case COMPLETE -> {
                    if (complete != null && !equivalent(complete, item.value())) {
                        index.resolve(field, CollectionStatus.CONFLICT);
                        return;
                    }
                    complete = item.value();
                }
                case PARTIAL -> partial = item.value();
                case COLLECTION_FAILED -> failed = true;
                default -> { /* 未采集不改变其他来源的实际观测。 */ }
            }
        }
        if (complete != null) {
            values.put(field.getCode(), complete);
            index.resolve(field, CollectionStatus.COMPLETE);
        } else if (failed) {
            index.resolve(field, CollectionStatus.COLLECTION_FAILED);
        } else if (partial != null) {
            index.resolve(field, CollectionStatus.PARTIAL);
        }
    }

    /** 同名组件在不同生态中可能指向不同模块，不得将相同字符串当作一致归属。 */
    private static boolean hasDifferentChannels(List<ScanEvidence> items) {
        EvidenceScope channel = null;
        for (ScanEvidence item : items) {
            if (item.collectionStatus() != CollectionStatus.COMPLETE || item.sourceType() == EvidenceSource.QUESTIONNAIRE
                    || item.value().isEmpty()) {
                continue;
            }
            if (channel != null && channel != item.collectionScope()) {
                return true;
            }
            channel = item.collectionScope();
        }
        return false;
    }

    /** 列表字段均表示集合，顺序和重复项不应制造冲突。 */
    private static boolean equivalent(JsonNode first, JsonNode second) {
        if (!first.isArray()) {
            return first.equals(second);
        }
        Set<String> left = new HashSet<>(CONVERTER.readStrings(first));
        Set<String> right = new HashSet<>(CONVERTER.readStrings(second));
        return left.equals(right);
    }
}
