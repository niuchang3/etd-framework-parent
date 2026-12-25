package org.etd.compliance.engine.core;

import java.util.Map;
import org.etd.compliance.engine.controller.vo.ComplianceFindingVO;
import org.etd.compliance.engine.evaluator.RuleDecision;
import org.etd.compliance.engine.model.RuleDefinitionModel;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.model.RuleI18nModel;

/** 将单条判断转成报告文案。只有违规结论才使用整改模板和风险等级。 */
final class RuleResultRenderer {

    private RuleResultRenderer() {
    }

    /** 保留统一证据引用和状态，按本次快照选择语言。 */
    static ComplianceFindingVO render(
            RuleDefinitionModel rule,
            RuleDecision decision,
            RuleEngineSnapshot snapshot,
            String locale) {
        CheckReason reason = decision.reason();
        Map<String, String> params = decision.params();
        ComplianceFindingVO vo = new ComplianceFindingVO();
        vo.setRuleCode(rule.getRuleCode());
        vo.setSeoSlug(rule.getSeoSlug());
        vo.setPillar(rule.getPillar());
        vo.setStatus(decision.status());
        vo.setEvidenceCodes(decision.evidenceCodes());
        vo.setGuidelineRef(rule.getGuidelineRef());
        vo.setOfficialDocUrl(rule.getOfficialDocUrl());
        vo.setPolicyCheckpointCodes(snapshot.getCheckpointCodeListByRule(rule.getRuleCode()));
        vo.setFreePreview(rule.getFreePreview());
        vo.setParams(params);
        vo.setTitle(rule.getRuleCode());
        vo.setSummary(reason.description(locale));
        if (reason != CheckReason.VIOLATION) {
            return vo;
        }
        vo.setSeverity(rule.getSeverity());
        RuleI18nModel i18n = snapshot.resolveI18n(rule.getId(), locale);
        if (i18n != null) {
            String rawTitle = applyTemplate(i18n.getTitle(), params);
            vo.setTitle(cleanUnresolvedPlaceholders(rawTitle));
            vo.setSummary(cleanUnresolvedPlaceholders(applyTemplate(i18n.getSummary(), params)));
            vo.setRemediationStepsMd(applyTemplate(i18n.getRemediationStepsMd(), params));
            vo.setAppealHint(applyTemplate(i18n.getAppealHint(), params));
        }
        return vo;
    }

    private static String applyTemplate(String text, Map<String, String> params) {
        if (text == null || params == null || params.isEmpty()) {
            return text;
        }
        String rendered = text;
        for (Map.Entry<String, String> entry : params.entrySet()) {
            rendered = rendered.replace("{{" + entry.getKey() + "}}", entry.getValue());
        }
        return rendered;
    }

    private static String cleanUnresolvedPlaceholders(String text) {
        if (text == null) {
            return null;
        }
        return text.replaceAll("\\s*[（(]\\{\\{[^}]+\\}\\}[）)]", "").replaceAll("\\{\\{[^}]+\\}\\}", "");
    }
}
