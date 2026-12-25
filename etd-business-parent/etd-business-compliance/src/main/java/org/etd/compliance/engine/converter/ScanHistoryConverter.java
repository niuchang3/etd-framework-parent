package org.etd.compliance.engine.converter;

import org.etd.compliance.engine.controller.vo.ScanReportVO;
import org.etd.compliance.engine.entity.ComplianceScanHistoryEntity;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;
import org.mapstruct.factory.Mappers;

/** 历史复用报告的百分比及整改计数。六态明细与脱敏 JSON 在落库时单独投影。 */
@Mapper
public interface ScanHistoryConverter {

    ScanHistoryConverter INSTANCE = Mappers.getMapper(ScanHistoryConverter.class);

    /** 仅投影同名摘要，主键、审计、状态计数与 JSON 字段由写入流程设置。 */
    @BeanMapping(unmappedTargetPolicy = ReportingPolicy.IGNORE)
    ComplianceScanHistoryEntity toHistory(ScanReportVO report);
}
