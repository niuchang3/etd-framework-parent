package org.etd.compliance.engine.core;

import java.net.URI;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.constant.RuleConditionProfile;
import org.etd.compliance.engine.model.RuleDefinitionModel;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.model.RuleI18nModel;
import org.etd.compliance.engine.model.RuleValidationResult;

/** 按实际命中分支检查官方链接与双语模板，不把展示时的语言回退作为配置依据。 */
final class RuleTextValidator {

    private static final Pattern PARAMETER = Pattern.compile("\\{\\{([A-Za-z][A-Za-z0-9_]*)}}");

    private RuleTextValidator() {
    }

    static void validate(RuleDefinitionModel rule, RuleConditionProfile profile, RuleEngineSnapshot snapshot,
            RuleValidationResult result) {
        String code = rule.getRuleCode();
        if (blank(rule.getGuidelineRef())) {
            result.reject(code, "guidelineRef", "缺少条款依据");
        }
        if (!isOfficialLink(rule.getOfficialDocUrl())) {
            result.reject(code, "officialDocUrl", "请填写带有效主机名的 HTTPS 官方地址");
        }
        Map<String, RuleI18nModel> texts = snapshot.getI18nByRuleId().get(rule.getId());
        if (texts == null) {
            result.reject(code, "i18n", "缺少中英文文案");
            return;
        }
        Set<String> allowed = profile.getTemplateParameters();
        Set<String> zh = validateTemplate(code, texts.get(ComplianceEngineConstant.LOCALE_ZH), "zh", allowed, result);
        Set<String> en = validateTemplate(code, texts.get(ComplianceEngineConstant.LOCALE_DEFAULT), "en", allowed, result);
        if (!zh.equals(en)) {
            result.reject(code, "i18n", "中英文模板的占位参数不一致");
        }
    }

    private static Set<String> validateTemplate(String code, RuleI18nModel text, String locale,
            Set<String> allowed, RuleValidationResult result) {
        String field = "i18n." + locale;
        if (text == null || blank(text.getTitle()) || blank(text.getSummary()) || blank(text.getRemediationStepsMd())) {
            result.reject(code, field, "标题、摘要和整改步骤均须填写");
            return Set.of();
        }
        String template = String.join("\n", text.getTitle(), text.getSummary(), text.getRemediationStepsMd(),
                text.getAppealHint() == null ? "" : text.getAppealHint());
        Set<String> names = new HashSet<>();
        Matcher matcher = PARAMETER.matcher(template);
        while (matcher.find()) {
            String name = matcher.group(1);
            names.add(name);
            if (!allowed.contains(name)) {
                result.reject(code, field, "该条件无法生成模板参数 " + name);
            }
        }
        String remainder = matcher.replaceAll("");
        if (remainder.contains("{{") || remainder.contains("}}")) {
            result.reject(code, field, "占位符格式不完整");
        }
        return names;
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    static boolean isOfficialLink(String address) {
        if (blank(address)) {
            return false;
        }
        try {
            URI uri = URI.create(address);
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && uri.getUserInfo() == null;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }
}
