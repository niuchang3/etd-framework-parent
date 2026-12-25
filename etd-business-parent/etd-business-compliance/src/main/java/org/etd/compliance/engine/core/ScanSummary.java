package org.etd.compliance.engine.core;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import org.etd.compliance.engine.constant.CheckStatus;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.controller.vo.ComplianceFindingVO;
import org.etd.compliance.engine.controller.vo.RemediationItemVO;
import org.etd.compliance.engine.controller.vo.ScanReportVO;
import org.etd.compliance.engine.model.RuleDefinitionModel;
import org.etd.compliance.engine.model.RuleEngineSnapshot;

/** 原始检查决定完成率和合规率，归并后的整改事项单独决定风险数。 */
public final class ScanSummary {

    private static final int PERCENT_SCALE = 2;

    private ScanSummary() {
    }

    /**
     * @param report 已包含当前构建证据、原始检查和六态计数的报告
     * @param snapshot 本次评估使用的固定规则快照
     * @param match 本次 SDK 匹配明细
     */
    public static void summarize(ScanReportVO report, RuleEngineSnapshot snapshot,
            SdkFingerprintMatcher.MatchResult match) {
        fillRates(report);
        RemediationGrouper grouper = new RemediationGrouper(report.getEvidence(), match.getVersions());
        List<ComplianceFindingVO> checks = report.getChecks();
        int criticalUnknown = 0;
        for (int index = 0; index < checks.size(); index++) {
            ComplianceFindingVO check = checks.get(index);
            RuleDefinitionModel rule = snapshot.getRules().get(index);
            if (!rule.getRuleCode().equals(check.getRuleCode())) {
                throw new IllegalStateException("原始检查与规则快照顺序不一致");
            }
            if (check.getStatus() == CheckStatus.UNKNOWN
                    && ComplianceEngineConstant.SEVERITY_BLOCKER.equals(rule.getSeverity())) {
                criticalUnknown++;
            }
            grouper.accept(rule, check);
        }
        report.setCriticalUnknownRuleCount(criticalUnknown);
        report.setVerifiedRemediations(grouper.verified());
        List<RemediationItemVO> items = grouper.items();
        report.setRemediations(items);
        countRisks(report, items);
    }

    static void fillRates(ScanReportVO report) {
        Map<CheckStatus, Integer> counts = report.getStatusCounts();
        int passed = counts.get(CheckStatus.PASSED);
        int verified = passed + counts.get(CheckStatus.FAILED);
        int incomplete = counts.get(CheckStatus.UNKNOWN) + counts.get(CheckStatus.ERROR);
        int automatic = verified + incomplete;
        report.setAutomaticRuleCount(automatic);
        report.setVerifiedRuleCount(verified);
        report.setPendingRuleCount(incomplete + counts.get(CheckStatus.MANUAL_REVIEW));
        BigDecimal completion = percentage(verified, automatic);
        BigDecimal compliance = percentage(passed, verified);
        report.setCompletionRate(completion);
        report.setVerifiedComplianceRate(compliance);
    }

    private static BigDecimal percentage(int numerator, int denominator) {
        if (denominator == 0) {
            return null;
        }
        BigDecimal total = BigDecimal.valueOf(denominator);
        return BigDecimal.valueOf(numerator).movePointRight(2).divide(total, PERCENT_SCALE, RoundingMode.HALF_UP);
    }

    private static void countRisks(ScanReportVO report, List<RemediationItemVO> items) {
        int blockers = 0;
        int warnings = 0;
        int infos = 0;
        for (RemediationItemVO item : items) {
            switch (item.severity()) {
                case ComplianceEngineConstant.SEVERITY_BLOCKER -> blockers++;
                case ComplianceEngineConstant.SEVERITY_WARNING -> warnings++;
                case ComplianceEngineConstant.SEVERITY_INFO -> infos++;
                default -> throw new IllegalStateException("整改项风险等级未注册");
            }
        }
        report.setRemediationCount(items.size());
        report.setBlockerCount(blockers);
        report.setWarningCount(warnings);
        report.setInfoCount(infos);
    }
}
