package org.etd.compliance.engine.core;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.etd.compliance.engine.constant.CheckStatus;
import org.etd.compliance.engine.constant.CollectionStatus;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.constant.EvidenceCode;
import org.etd.compliance.engine.constant.EvidenceSource;
import org.etd.compliance.engine.constant.RuleConditionField;
import org.etd.compliance.engine.controller.vo.ComplianceFindingVO;
import org.etd.compliance.engine.controller.vo.RemediationItemVO;
import org.etd.compliance.engine.core.SdkFingerprintMatcher.DependencyVersion;
import org.etd.compliance.engine.model.RuleDefinitionModel;
import org.etd.compliance.engine.model.ScanEvidence;

/** 仅在一次构建的固定快照内归并。相同开关或相似文案不能证明整改动作相同。 */
final class RemediationGrouper {

    private static final List<String> SEVERITIES = List.of(ComplianceEngineConstant.SEVERITY_BLOCKER,
            ComplianceEngineConstant.SEVERITY_WARNING, ComplianceEngineConstant.SEVERITY_INFO);
    private static final Comparator<ComplianceFindingVO> BY_SEVERITY =
            Comparator.comparingInt(check -> SEVERITIES.indexOf(check.getSeverity()));

    private final Map<Target, Versions> dependencies = new LinkedHashMap<>();
    private final Map<Target, List<ComplianceFindingVO>> failures = new LinkedHashMap<>();
    private final Map<String, List<String>> passed = new LinkedHashMap<>();

    RemediationGrouper(List<ScanEvidence> evidence, List<DependencyVersion> observations) {
        Set<String> locations = dependencyLocations(evidence);
        for (DependencyVersion observation : observations) {
            for (String location : locations) {
                Target target = new Target(null, observation.sdkCode(), observation.dependency(), location);
                Versions versions = dependencies.computeIfAbsent(target, key -> new Versions(observation.minimum()));
                versions.add(observation);
            }
        }
    }

    /** 归并器只接收解析后完整且一致的依赖清单。相同清单的问卷确认不重复计算文件位置。 */
    private Set<String> dependencyLocations(List<ScanEvidence> evidence) {
        Set<String> locations = new LinkedHashSet<>();
        Set<String> questionnaire = new LinkedHashSet<>();
        for (ScanEvidence item : evidence) {
            if (!item.currentBuild() || item.evidenceCode() != EvidenceCode.RAW_DEPENDENCIES
                    || item.collectionStatus() != CollectionStatus.COMPLETE) {
                continue;
            }
            if (item.sourceType() == EvidenceSource.QUESTIONNAIRE) {
                questionnaire.add(item.sourceLocation());
            } else {
                locations.add(item.sourceLocation());
            }
        }
        return locations.isEmpty() ? questionnaire : locations;
    }

    /** 版本问题按升级对象归并，其他规则各自保留独立整改动作。 */
    void accept(RuleDefinitionModel rule, ComplianceFindingVO check) {
        if (check.getStatus() != CheckStatus.FAILED && check.getStatus() != CheckStatus.PASSED) {
            return;
        }
        if (ComplianceEngineConstant.EVAL_MIN_SDK_VERSION.equals(rule.getEvaluatorType())) {
            acceptVersionRule(rule, check);
            return;
        }
        Target target = new Target(rule.getRuleCode(), null, null, null);
        record(target, check);
    }

    private void acceptVersionRule(RuleDefinitionModel rule, ComplianceFindingVO check) {
        String sdkCode = rule.getCondition().path(RuleConditionField.SDK_CODE.getCode()).textValue();
        boolean matchedFailure = false;
        for (Map.Entry<Target, Versions> entry : dependencies.entrySet()) {
            Target target = entry.getKey();
            if (sdkCode != null && !sdkCode.equals(target.sdkCode())) {
                continue;
            }
            Versions versions = entry.getValue();
            if (check.getStatus() == CheckStatus.FAILED && !versions.outdated.isEmpty()) {
                matchedFailure = true;
                record(target, check);
            } else if (check.getStatus() == CheckStatus.PASSED && versions.verified()) {
                record(target, check);
            }
        }
        if (check.getStatus() == CheckStatus.FAILED && !matchedFailure) {
            throw new IllegalStateException("缺少未通过版本检查对应的依赖观测 " + rule.getRuleCode());
        }
    }

    private void record(Target target, ComplianceFindingVO check) {
        if (check.getStatus() == CheckStatus.PASSED) {
            passed.computeIfAbsent(target.key(), key -> new ArrayList<>()).add(check.getRuleCode());
        } else {
            failures.computeIfAbsent(target, key -> new ArrayList<>()).add(check);
        }
    }

    Map<String, List<String>> verified() {
        return passed;
    }

    List<RemediationItemVO> items() {
        List<RemediationItemVO> items = new ArrayList<>();
        for (Map.Entry<Target, List<ComplianceFindingVO>> entry : failures.entrySet()) {
            Target target = entry.getKey();
            List<ComplianceFindingVO> rules = entry.getValue();
            rules.sort(BY_SEVERITY);
            List<String> codes = rules.stream().map(ComplianceFindingVO::getRuleCode).toList();
            Versions versions = dependencies.get(target);
            List<String> outdated = versions == null ? List.of() : List.copyOf(versions.outdated);
            String minimum = versions == null ? null : versions.minimum;
            String severity = rules.getFirst().getSeverity();
            RemediationItemVO item = new RemediationItemVO(target.key(), severity, codes, target.sdkCode(),
                    target.dependency(), target.location(), outdated, minimum);
            items.add(item);
        }
        items.sort(Comparator.comparingInt(item -> SEVERITIES.indexOf(item.severity())));
        return items;
    }

    /** 复扫时版本升级不能改变问题身份。版本和门槛作为本次证据单独展示。 */
    private record Target(String ruleCode, String sdkCode, String dependency, String location) {

        String key() {
            if (ruleCode != null) {
                return ruleCode;
            }
            String identity = String.join("\u0000", ComplianceEngineConstant.EVAL_MIN_SDK_VERSION,
                    sdkCode, dependency, location);
            byte[] bytes = identity.getBytes(StandardCharsets.UTF_8);
            return UUID.nameUUIDFromBytes(bytes).toString();
        }
    }

    /** 同一模块一次升级可修复多个旧版本。缺少版本的观测不能证明已修复。 */
    private static final class Versions {
        private final String minimum;
        private final Set<String> outdated = new LinkedHashSet<>();
        private boolean missing;

        Versions(String minimum) {
            this.minimum = minimum;
        }

        void add(DependencyVersion version) {
            if (version.compliant() == null) {
                missing = true;
            } else if (!version.compliant()) {
                outdated.add(version.version());
            }
        }

        boolean verified() {
            return !missing && outdated.isEmpty();
        }
    }
}
