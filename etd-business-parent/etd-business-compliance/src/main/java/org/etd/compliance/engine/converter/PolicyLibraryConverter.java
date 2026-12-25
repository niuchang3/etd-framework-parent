package org.etd.compliance.engine.converter;

import java.util.List;
import org.etd.compliance.engine.controller.vo.PolicyLibraryVO;
import org.etd.compliance.engine.model.RuleDefinitionModel;
import org.etd.compliance.engine.entity.CompliancePolicySourceEntity;
import org.etd.compliance.engine.entity.CompliancePolicyClauseEntity;
import org.etd.compliance.engine.entity.CompliancePolicyRequirementEntity;
import org.etd.compliance.engine.entity.CompliancePolicyCheckpointEntity;
import org.etd.compliance.engine.entity.CompliancePolicyCheckpointRuleEntity;
import org.etd.compliance.engine.model.PolicyLibrary;
import org.mapstruct.Mapper;
import org.mapstruct.factory.Mappers;

/** 官方政策库只读投影。 */
@Mapper
public interface PolicyLibraryConverter {

    /** 无状态转换器。 */
    PolicyLibraryConverter INSTANCE = Mappers.getMapper(PolicyLibraryConverter.class);

    /** 规则列表仅展示目录标识、范围、标题及原有引用。 */
    PolicyLibraryVO.RuleReference toReference(RuleDefinitionModel rule, String title);

    /** 仅投影政策出处的业务字段，不暴露底层主键及内部审计列。 */
    List<PolicyLibrary.Source> toSourceList(List<CompliancePolicySourceEntity> rows);

    /** 仅投影官方文件条款的业务字段，不暴露底层主键及内部审计列。 */
    List<PolicyLibrary.Clause> toClauseList(List<CompliancePolicyClauseEntity> rows);

    /** 仅投影政策义务及适用范围的业务字段，不暴露底层主键及内部审计列。 */
    List<PolicyLibrary.Requirement> toRequirementList(List<CompliancePolicyRequirementEntity> rows);

    /** 仅投影政策检查点的业务字段，不暴露底层主键及内部审计列。 */
    List<PolicyLibrary.Checkpoint> toCheckpointList(List<CompliancePolicyCheckpointEntity> rows);

    /** 仅投影检查点与规则的关联的业务字段，不暴露底层主键及内部审计列。 */
    List<PolicyLibrary.CheckpointRule> toCheckpointRuleList(List<CompliancePolicyCheckpointRuleEntity> rows);
}
