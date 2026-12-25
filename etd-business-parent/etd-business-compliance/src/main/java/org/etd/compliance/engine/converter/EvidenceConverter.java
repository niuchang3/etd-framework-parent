package org.etd.compliance.engine.converter;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.etd.compliance.engine.constant.EvidenceConfidence;
import org.etd.compliance.engine.controller.dto.EvidenceInputDTO;
import org.etd.compliance.engine.controller.dto.ScanRequestDTO;
import org.etd.compliance.engine.model.ScanEvidence;
import org.etd.compliance.engine.model.ScanFacts;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;
import org.mapstruct.ReportingPolicy;
import org.mapstruct.factory.Mappers;

/** 仅将已验证类型、已完成构建隔离和冲突检查的字段投影到评估模型。 */
@Mapper
public interface EvidenceConverter {

    EvidenceConverter INSTANCE = Mappers.getMapper(EvidenceConverter.class);

    /** 只复制扫描上下文，凭据只在商店探测入口使用。 */
    @BeanMapping(unmappedTargetPolicy = ReportingPolicy.IGNORE)
    ScanFacts createFacts(ScanRequestDTO request);

    /** 将同一次观测和服务端推导的归属及可信度合并。 */
    ScanEvidence toEvidence(EvidenceInputDTO input, boolean currentBuild, EvidenceConfidence confidence);

    /** 输出时用经过裁剪的值代替内部观测值。 */
    @Mapping(target = "value", source = "visible")
    ScanEvidence project(ScanEvidence item, JsonNode visible);

    /** 字段名来自 EvidenceCode 白名单，不接受客户端任意属性写入。 */
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "evidence", ignore = true)
    void populateFacts(Map<String, JsonNode> values, @MappingTarget ScanFacts facts);

    default Boolean readFlag(JsonNode node) {
        return node.booleanValue();
    }

    default Integer readInteger(JsonNode node) {
        return node.intValue();
    }

    default Long readSize(JsonNode node) {
        return node.longValue();
    }

    default String readText(JsonNode node) {
        return node.textValue();
    }

    default List<String> readStrings(JsonNode node) {
        List<String> result = new ArrayList<>();
        for (JsonNode item : node) {
            result.add(item.textValue());
        }
        return result;
    }

    default Map<String, String> readKeys(JsonNode node) {
        Map<String, String> result = new LinkedHashMap<>();
        for (Map.Entry<String, JsonNode> entry : node.properties()) {
            result.put(entry.getKey(), entry.getValue().textValue());
        }
        return result;
    }
}
