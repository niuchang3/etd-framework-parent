package org.etd.compliance.engine.core;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.etd.compliance.engine.evaluator.AdvertisingEvaluator;
import org.etd.compliance.engine.evaluator.AndroidEvaluator;
import org.etd.compliance.engine.evaluator.BinaryEvaluator;
import org.etd.compliance.engine.evaluator.ConfigurationEvaluator;
import org.etd.compliance.engine.evaluator.MetadataEvaluator;
import org.etd.compliance.engine.evaluator.PaymentEvaluator;
import org.etd.compliance.engine.evaluator.PrivacyEvaluator;
import org.etd.compliance.engine.evaluator.RuleEvaluator;
import org.etd.compliance.engine.evaluator.SdkEvaluator;
import org.etd.compliance.engine.evaluator.StoreEvaluator;
import org.etd.compliance.engine.evaluator.VersionEvaluator;
import org.etd.compliance.engine.evaluator.WebProbeEvaluator;
import org.springframework.stereotype.Component;

/** 按目录编码建立唯一索引。实例无请求状态，启动时拒绝重复注册。 */
@Component
public final class RuleEvaluatorRegistry {

    private final Map<String, RuleEvaluator> byType;

    /** 装配全部领域。新增同领域类型只需在对应枚举中实现。 */
    public RuleEvaluatorRegistry() {
        this(VersionEvaluator.values(),
                SdkEvaluator.values(),
                PrivacyEvaluator.values(),
                AdvertisingEvaluator.values(),
                PaymentEvaluator.values(),
                MetadataEvaluator.values(),
                WebProbeEvaluator.values(),
                StoreEvaluator.values(),
                AndroidEvaluator.values(),
                BinaryEvaluator.values(),
                ConfigurationEvaluator.values());
    }

    RuleEvaluatorRegistry(RuleEvaluator[]... groups) {
        Map<String, RuleEvaluator> entries = new LinkedHashMap<>();
        for (RuleEvaluator[] group : groups) {
            for (RuleEvaluator evaluator : group) {
                String type = evaluator.getType();
                if (type == null || type.isBlank() || entries.putIfAbsent(type, evaluator) != null) {
                    throw new IllegalStateException("评估器类型为空或重复注册 " + type);
                }
            }
        }
        byType = Map.copyOf(entries);
    }

    /** 缺少实现属于执行异常，禁止按未命中处理。 */
    RuleEvaluator require(String type) {
        RuleEvaluator evaluator = type == null ? null : byType.get(type);
        if (evaluator == null) {
            throw new IllegalArgumentException("未注册的评估器 " + type);
        }
        return evaluator;
    }

    /** 供规则目录一致性检查使用，返回实际可执行的类型。 */
    Set<String> getRegisteredTypes() {
        return byType.keySet();
    }
}
