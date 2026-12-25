package org.etd.compliance.engine.core;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.model.RuleValidationResult;
import org.springframework.stereotype.Component;

/** 串行加载、校验和切换目录。扫描只读取已通过校验的快照，无需等待刷新。 */
@Component
@RequiredArgsConstructor
public class RuleEngineSnapshotManager {

    private final RuleSnapshotLoader loader;
    private final RuleConfigurationValidator validator;
    private volatile RuleEngineSnapshot current;

    /** 冷启动时没有可用的旧快照，任一阻断错误都必须终止启动。 */
    @PostConstruct
    public void init() {
        Inspection initial = reload();
        if (!initial.applied()) {
            throw new IllegalStateException("规则目录校验失败，无法启动：" + initial.validation().getErrors());
        }
    }

    /** @return 当前已完整生效的规则快照 */
    public RuleEngineSnapshot getSnapshot() {
        RuleEngineSnapshot snapshot = current;
        if (snapshot == null) {
            throw new IllegalStateException("合规规则尚未加载");
        }
        return snapshot;
    }

    /** 仅用于历史查阅，绝不替换扫描中的生效引用。 */
    public RuleEngineSnapshot readPublished(String version) {
        return loader.readPublished(version);
    }

    /** @return 只读预检结果，不改变当前快照或加载时间 */
    public synchronized Inspection validate() {
        return inspect(false);
    }

    /** @return 重新读取数据库的生效版本，绝不从工作表热发布 */
    public synchronized Inspection reload() {
        return inspect(true);
    }

    private Inspection inspect(boolean apply) {
        RuleEngineSnapshot candidate;
        try {
            candidate = apply ? loader.load() : loader.loadWorking();
        } catch (RuleLoadException ex) {
            RuleValidationResult failure = new RuleValidationResult(null, 0);
            failure.reject(ex.code, ex.field, ex.getMessage());
            return new Inspection(false, current, failure);
        }
        RuleValidationResult validation = validator.validate(candidate);
        boolean applied = apply && validation.isValid();
        if (applied) {
            current = candidate;
        }
        return new Inspection(applied, current, validation);
    }

    /**
     * @param applied 本次是否已切换
     * @param active 本次操作结束时生效的快照，仅冷启动失败时为空
     * @param validation 本次候选目录的校验结果
     */
    public record Inspection(boolean applied, RuleEngineSnapshot active, RuleValidationResult validation) {
    }
}
