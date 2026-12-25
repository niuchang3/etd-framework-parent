package org.etd.compliance.engine.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import lombok.Getter;

/** 每次候选快照独立的校验报告。错误阻止切换，提示仅供复核。 */
public final class RuleValidationResult {

    /** 排查一条配置问题所需的位置与说明，不携带原始 JSON 或异常堆栈。
     * @param ruleCode 规则编码或 SDK、发布记录等目录对象标识
     * @param field 有问题的字段路径
     * @param message 可操作的中文说明
     */
    public record Issue(String ruleCode, String field, String message) {
    }

    /** 候选版本，加载失败时可能为空。 */
    @Getter
    private final String candidateVersion;
    /** 实际进入校验的启用规则数。 */
    @Getter
    private final int ruleCount;
    private final List<Issue> errors = new ArrayList<>();
    private final List<Issue> warnings = new ArrayList<>();

    public RuleValidationResult(String candidateVersion, int ruleCount) {
        this.candidateVersion = candidateVersion;
        this.ruleCount = ruleCount;
    }

    /** 仅当不存在阻断问题时允许装载。 */
    public boolean isValid() {
        return errors.isEmpty();
    }

    public List<Issue> getErrors() {
        return Collections.unmodifiableList(errors);
    }

    public List<Issue> getWarnings() {
        return Collections.unmodifiableList(warnings);
    }

    /** 记录阻止整个候选版本生效的错误。 */
    public void reject(String code, String field, String message) {
        Issue issue = new Issue(code, field, message);
        errors.add(issue);
    }

    /** 记录需要业务复核的非阻断提示。 */
    public void warn(String code, String field, String message) {
        Issue issue = new Issue(code, field, message);
        warnings.add(issue);
    }
}
