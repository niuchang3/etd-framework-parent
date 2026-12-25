package org.etd.compliance.engine.controller.vo;

import java.util.List;

/**
 * 单个整改事项。关联规则的原始结论、整改文案和官方依据通过报告 checks 查阅。
 * @param key 复扫定位标识，限同一平台和应用内比较，不含原始路径
 * @param severity 关联规则中的最高风险等级
 * @param ruleCodes 关联的未通过规则，最高风险在前
 * @param sdkCode 需要升级的 SDK 编码
 * @param dependency 需要升级的依赖坐标
 * @param sourceLocation 依赖所在的证据相对位置
 * @param detectedVersions 该位置低于最低要求的版本
 * @param requiredVersion 当前平台的最低版本
 */
public record RemediationItemVO(String key, String severity, List<String> ruleCodes, String sdkCode,
        String dependency, String sourceLocation, List<String> detectedVersions, String requiredVersion) {
}
