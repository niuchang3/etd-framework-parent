package org.etd.compliance.engine.controller.vo;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import org.etd.compliance.engine.model.PolicyLibrary;

/**
 * 指定发布版本的官方政策库与待核对规则。
 * @param releaseVersion 规则版本
 * @param snapshotHash 版本内容标识
 * @param executorVersion 版本依赖的执行器
 * @param library 政策依据链
 * @param ruleList 全部启用规则，正式关联只认检查点映射
 */
public record PolicyLibraryVO(String releaseVersion, String snapshotHash, String executorVersion,
        PolicyLibrary library, List<RuleReference> ruleList) {

    /**
     * 规则原有引用，仅供与正式依据对照。
     * @param ruleCode 规则编码
     * @param title 本地化标题
     * @param platform 规则平台
     * @param targetMarkets 适用市场
     * @param guidelineRef 原有条款提示
     * @param officialDocUrl 原有参考链接
     * @param severity 规则定义的风险级别，不代表本次检查命中
     * @param evaluatorType 评估器类型
     * @param condition 当时的原始判定条件
     */
    public record RuleReference(String ruleCode, String title, String platform, List<String> targetMarkets,
            String guidelineRef, String officialDocUrl, String severity,
            String evaluatorType, JsonNode condition) {
    }
}
