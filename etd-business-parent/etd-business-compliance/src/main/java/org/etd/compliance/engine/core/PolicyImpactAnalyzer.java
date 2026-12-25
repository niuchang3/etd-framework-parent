package org.etd.compliance.engine.core;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.etd.compliance.engine.model.PolicyImpact;
import org.etd.compliance.engine.model.PolicyLibrary;
import org.etd.compliance.engine.model.RuleDefinitionModel;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.model.SdkCatalogModel;
import org.etd.compliance.engine.model.SdkKnowledge;

/** 从同一已生效快照取显式关联，正文关键词只帮助人工优先定位。 */
public final class PolicyImpactAnalyzer {
    private static final Pattern DATE = Pattern.compile("(?i)\\b(?:20\\d{2}[-/]\\d{1,2}[-/]\\d{1,2}|"
            + "(?:Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|"
            + "Sep(?:tember)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?) \\d{1,2},? 20\\d{2})\\b"
            + "|20\\d{2}年\\d{1,2}月\\d{1,2}日");
    private static final Pattern SCOPE = Pattern.compile(
            "(?i)\\b(apps?|developers?|updates?|applies to|applicable|except|effective|must|starting|SDKs?)\\b|适用|必须|生效|应用|开发者");

    private PolicyImpactAnalyzer() {
    }

    /** 仅用于官方文档，地址或编码未发布时保留未映射标记，防止错误归因。 */
    public static PolicyImpact analyze(RuleEngineSnapshot snapshot, String code, String url, PolicyDifference diff) {
        PolicyLibrary library = snapshot.getPolicies();
        boolean linked = library.sourceList().stream().anyMatch(source -> source.sourceCode().equals(code)
                && source.official() && PolicyDocument.sameDocument(source.sourceUrl(), url));
        List<PolicyLibrary.Clause> clauses = library.clauseList().stream()
                .filter(item -> linked && item.sourceCode().equals(code)).toList();
        List<String> clauseCodes = clauses.stream().map(PolicyLibrary.Clause::clauseCode).toList();
        List<PolicyLibrary.Requirement> requirements = library.requirementList().stream()
                .filter(item -> clauseCodes.contains(item.clauseCode())).toList();
        List<String> requirementCodes = requirements.stream().map(PolicyLibrary.Requirement::requirementCode).toList();
        List<PolicyLibrary.Checkpoint> points = library.checkpointList().stream()
                .filter(item -> requirementCodes.contains(item.requirementCode())).toList();
        List<String> pointCodes = points.stream().map(PolicyLibrary.Checkpoint::checkpointCode).toList();
        List<PolicyLibrary.CheckpointRule> links = library.checkpointRuleList().stream()
                .filter(item -> pointCodes.contains(item.checkpointCode())).toList();
        ModuleImpact modules = findModules(snapshot, url, links);
        List<String> located = locateClauses(clauses, diff);
        List<String> dates = findDates(diff.added());
        List<String> scope = diff.added().stream().filter(line -> SCOPE.matcher(line).find()).toList();
        return new PolicyImpact(linked, located, clauses, requirements, points, links,
                modules.sources(), modules.rules(), modules.references(), dates, scope);
    }

    private static List<String> locateClauses(List<PolicyLibrary.Clause> clauses, PolicyDifference diff) {
        List<String> located = new ArrayList<>();
        for (PolicyLibrary.Clause clause : clauses) {
            Matcher match = PolicyDifference.NUMBER.matcher(clause.locator());
            while (match.find()) {
                if (diff.sectionNumbers().contains(match.group())) {
                    located.add(clause.clauseCode());
                    break;
                }
            }
        }
        return located;
    }

    private static List<String> findDates(List<String> lines) {
        Set<String> dates = new LinkedHashSet<>();
        for (String line : lines) {
            Matcher match = DATE.matcher(line);
            while (match.find()) {
                dates.add(match.group());
            }
        }
        return List.copyOf(dates);
    }

    private static ModuleImpact findModules(RuleEngineSnapshot snapshot, String url, List<PolicyLibrary.CheckpointRule> links) {
        List<String> policies = links.stream().map(PolicyLibrary.CheckpointRule::ruleCode).toList();
        Set<String> modules = new LinkedHashSet<>();
        Set<String> rules = new LinkedHashSet<>();
        Set<String> references = new LinkedHashSet<>();
        for (SdkCatalogModel module : snapshot.getSdks()) {
            boolean direct = citesDocument(module.getSources(), url);
            if (direct) {
                modules.add(module.getSdkCode());
            }
            for (RuleDefinitionModel rule : snapshot.getRules()) {
                boolean associated = policies.contains(rule.getRuleCode());
                if ((direct || associated) && SdkRuleReference.referencesModule(rule.getCondition(), module)) {
                    if (direct) {
                        rules.add(rule.getRuleCode());
                    }
                    if (associated) {
                        references.add(module.getSdkCode());
                    }
                }
            }
        }
        return new ModuleImpact(List.copyOf(modules), List.copyOf(rules), List.copyOf(references));
    }

    private static boolean citesDocument(List<SdkKnowledge.Source> sources, String url) {
        for (SdkKnowledge.Source source : sources) {
            if (PolicyDocument.sameDocument(source.url(), url)) {
                return true;
            }
        }
        return false;
    }

    /** 直接引用文件的模块、引用这些模块的规则、条款规则涉及的模块分开保存。 */
    private record ModuleImpact(List<String> sources, List<String> rules, List<String> references) {
    }
}
