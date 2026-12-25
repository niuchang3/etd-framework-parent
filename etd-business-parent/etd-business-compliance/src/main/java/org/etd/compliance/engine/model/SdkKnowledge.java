package org.etd.compliance.engine.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** 随模块一同封存的 SDK 资料。各项通过模块内的来源编码定位原文。 */
public final class SdkKnowledge {

    private SdkKnowledge() {
    }

    /**
     * SDK 资料来源。
     * @param sourceCode 模块内来源编码
     * @param url 原文地址
     * @param applicableVersion 适用版本，空表示资料未限定
     * @param verifiedAt 原资料核对时间
     */
    public record Source(
            String sourceCode,
            String url,
            String applicableVersion,
            Instant verifiedAt) {
    }

    /**
     * SDK 平台指纹。
     * @param platform ios、android 或 both
     * @param ecosystem 采集渠道
     * @param matchMode EXACT 精确，NAMESPACE 命名空间边界
     * @param identifier 依赖或包标识
     * @param sourceCode 模块内来源编码
     */
    public record Fingerprint(
            String platform,
            String ecosystem,
            String matchMode,
            String identifier,
            String sourceCode) {
    }

    /**
     * SDK 版本依据。
     * @param platform 适用平台
     * @param ruleKind BASELINE 目录参考、STORE_MINIMUM 商店强制、VENDOR_END 停止支持、RECOMMENDED 推荐、CURRENT 当前、CERTIFIED 认证
     * @param versionValue 具体版本
     * @param scope 适用场景
     * @param effectiveFrom 生效日（含）
     * @param effectiveUntil 失效日（不含）
     * @param sourceCode 模块内来源编码
     */
    public record VersionRule(
            String platform,
            String ruleKind,
            String versionValue,
            String scope,
            LocalDate effectiveFrom,
            LocalDate effectiveUntil,
            String sourceCode) {
    }

    /**
     * SDK 模块依赖。
     * @param platform 适用平台
     * @param targetCode 被依赖模块编码
     * @param relation DIRECT 直接或 TRANSITIVE 间接
     * @param conditionText 版本或引入条件
     * @param sourceCode 模块内来源编码
     */
    public record Dependency(
            String platform,
            String targetCode,
            String relation,
            String conditionText,
            String sourceCode) {
    }

    /**
     * SDK 数据行为线索。
     * @param platform 适用平台
     * @param dataType 数据类型
     * @param purposes 用途列表
     * @param collected 是否可能收集
     * @param shared 是否可能共享，空为未知
     * @param tracking 是否用于跟踪，空为未知
     * @param linked 是否关联用户，空为未知
     * @param activation DEFAULT 默认、OPTIONAL 可选、UNCONFIRMED 待核实
     * @param conditionText 触发条件与确认范围
     * @param sourceCode 模块内来源编码
     */
    public record Practice(
            String platform,
            String dataType,
            List<String> purposes,
            Boolean collected,
            Boolean shared,
            Boolean tracking,
            Boolean linked,
            String activation,
            String conditionText,
            String sourceCode) {
    }

    /**
     * SDK 政策与申报提示。
     * @param platform 适用平台
     * @param policyKind 申报类型或政策主题
     * @param policyValue 域名、标识、API 分类或要求
     * @param reasonCodes 允许原因代码
     * @param conditionText 适用条件
     * @param sourceCode 模块内来源编码
     */
    public record Policy(
            String platform,
            String policyKind,
            String policyValue,
            List<String> reasonCodes,
            String conditionText,
            String sourceCode) {
    }
}
