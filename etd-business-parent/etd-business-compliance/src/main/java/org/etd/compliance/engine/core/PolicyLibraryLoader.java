package org.etd.compliance.engine.core;

import java.util.List;
import org.etd.compliance.engine.converter.PolicyLibraryConverter;
import org.etd.compliance.engine.model.PolicyLibrary;
import org.etd.compliance.engine.model.RuleArchive;

/** 政策依据只从当前封存读取，禁止拼接工作表中的更新。 */
final class PolicyLibraryLoader {
    private PolicyLibraryLoader() {
    }

    /** 使用发布时冻结的正式来源、条款和检查点组装目录。 */
    static PolicyLibrary loadLibrary(RuleArchive archive) {
        PolicyLibraryConverter converter = PolicyLibraryConverter.INSTANCE;
        List<PolicyLibrary.Source> sources = converter.toSourceList(archive.sources());
        List<PolicyLibrary.Clause> clauses = converter.toClauseList(archive.clauses());
        List<PolicyLibrary.Requirement> requirements = converter.toRequirementList(archive.requirements());
        List<PolicyLibrary.Checkpoint> points = converter.toCheckpointList(archive.checkpoints());
        List<PolicyLibrary.CheckpointRule> links = converter.toCheckpointRuleList(archive.links());
        return new PolicyLibrary(sources, clauses, requirements, points, links);
    }
}
