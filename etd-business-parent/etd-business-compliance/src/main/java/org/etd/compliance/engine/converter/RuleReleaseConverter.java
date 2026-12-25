package org.etd.compliance.engine.converter;

import java.util.List;
import org.etd.compliance.engine.controller.dto.ReleaseTransitionDTO;
import org.etd.compliance.engine.controller.vo.RuleReleaseVO;
import org.etd.compliance.engine.entity.ComplianceRuleReleaseEntity;
import org.etd.compliance.engine.model.ReleaseTransition;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.factory.Mappers;

/** 隔离发布请求、只读列表和数据库实体。 */
@Mapper
public interface RuleReleaseConverter {
    /** 无状态转换器。 */
    RuleReleaseConverter INSTANCE = Mappers.getMapper(RuleReleaseConverter.class);

    /** 仅暴露操作者需要确认的元数据。 */
    @Mapping(target = "revision", source = "version")
    RuleReleaseVO toView(ComplianceRuleReleaseEntity row);

    /** 转换目录，保持发布时间排序。 */
    List<RuleReleaseVO> toViewList(List<ComplianceRuleReleaseEntity> rows);

    /** 保留客户端确认时的版本及修订号。 */
    ReleaseTransition toTransition(ReleaseTransitionDTO request);
}
