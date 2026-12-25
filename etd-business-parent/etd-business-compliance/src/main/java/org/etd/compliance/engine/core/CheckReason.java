package org.etd.compliance.engine.core;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.etd.compliance.engine.constant.CheckStatus;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;

/** 与失败项整改文案分离，避免未验证的检查显示为确定违规。 */
@RequiredArgsConstructor
public enum CheckReason {
    VERIFIED(CheckStatus.PASSED, "已核对提交的信息，符合本项要求。", "The supplied evidence meets this requirement."),
    VIOLATION(CheckStatus.FAILED, "已检测到与要求不符的证据。", "Evidence conflicts with this requirement."),
    PLATFORM(CheckStatus.NOT_APPLICABLE, "本规则适用于其他平台。", "This rule applies to another platform."),
    REGION(CheckStatus.NOT_APPLICABLE, "所选发行市场不在规则范围内。", "The selected markets are outside this rule’s scope."),
    SCENARIO(CheckStatus.NOT_APPLICABLE, "当前应用不满足规则的触发条件。", "This scenario does not apply to the app."),
    CONFLICT(CheckStatus.UNKNOWN, "同一构建的证据不一致，请核对来源和实际值。", "Evidence for this build conflicts. Review the sources."),
    PARTIAL(CheckStatus.UNKNOWN, "采集范围不完整，请补充完整证据。", "Only partial evidence was collected."),
    COLLECTION(CheckStatus.ERROR, "本项依赖的证据采集失败，请重新采集。", "Evidence collection failed. Retry collection."),
    MARKETS(CheckStatus.UNKNOWN, "请补充目标发行市场。", "Specify the target markets."),
    TARGET(CheckStatus.UNKNOWN, "请提供 Android 构建的 targetSdkVersion。", "Provide the Android targetSdkVersion."),
    QUESTION(CheckStatus.UNKNOWN, "请补充相关业务问卷选项。", "Complete the relevant questionnaire fields."),
    DEPENDENCIES(CheckStatus.UNKNOWN, "请补充 SDK 依赖清单及版本。", "Provide SDK dependencies and versions."),
    INPUT(CheckStatus.UNKNOWN, "缺少本项检查所需的应用信息，请补充后复扫。", "Provide the missing app data and rescan."),
    URL(CheckStatus.UNKNOWN, "缺少可用的页面或域名探测结果，请核对地址和探测开关。", "Check the URL and enable probing."),
    STORE(CheckStatus.UNKNOWN, "缺少完整的商店后台数据，请核对查询权限与返回指标。", "Check store access and missing metrics."),
    REVIEW(CheckStatus.MANUAL_REVIEW, "发现需人工核实的线索，请结合实际功能及条款确认。", "Review the signals against actual app behavior."),
    PROBE(CheckStatus.ERROR, "探测未成功，请检查网络或服务状态后重试。", "Probe failed. Check connectivity and retry."),
    PARSE(CheckStatus.ERROR, "版本号解析失败，请核对输入格式。", "Version parsing failed. Check the input format."),
    EXECUTION(CheckStatus.ERROR, "规则执行异常，请检查规则配置及实现。", "Rule execution failed. Check its configuration.");

    @Getter
    private final CheckStatus status;
    private final String zh;
    private final String en;

    String description(String locale) {
        return ComplianceEngineConstant.LOCALE_ZH.equalsIgnoreCase(locale) ? zh : en;
    }
}
