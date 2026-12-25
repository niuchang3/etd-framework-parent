package org.etd.compliance.engine.constant;

import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 采集范围。使用显式协议编码，禁止由文件名、版本前缀或异常文本推断。 */
@Getter
@RequiredArgsConstructor
public enum EvidenceScope {
    /** iOS 安装包。 */
    IPA("IPA", EvidenceSource.BINARY, ComplianceEngineConstant.PLATFORM_IOS),
    /** Android APK。 */
    APK("APK", EvidenceSource.BINARY, ComplianceEngineConstant.PLATFORM_ANDROID),
    /** Android App Bundle。 */
    AAB("AAB", EvidenceSource.BINARY, ComplianceEngineConstant.PLATFORM_ANDROID),
    /** Android XAPK。 */
    XAPK("XAPK", EvidenceSource.BINARY, ComplianceEngineConstant.PLATFORM_ANDROID),
    /** Android APK 集合。 */
    APKS("APKS", EvidenceSource.BINARY, ComplianceEngineConstant.PLATFORM_ANDROID),
    /** 外部专项检查。 */
    EXTERNAL_CHECKS("EXTERNAL_CHECKS", EvidenceSource.BINARY, ComplianceEngineConstant.PLATFORM_BOTH),
    /** 独立 Android 清单。 */
    ANDROID_MANIFEST("ANDROID_MANIFEST", EvidenceSource.PROJECT_CONFIG, ComplianceEngineConstant.PLATFORM_ANDROID),
    /** 独立 Info.plist。 */
    INFO_PLIST("INFO_PLIST", EvidenceSource.PROJECT_CONFIG, ComplianceEngineConstant.PLATFORM_IOS),
    /** Gradle 发布运行时依赖。 */
    GRADLE_RUNTIME("GRADLE_RUNTIME", EvidenceSource.PROJECT_CONFIG, ComplianceEngineConstant.PLATFORM_ANDROID),
    /** CocoaPods 锁文件。 */
    COCOAPODS("COCOAPODS", EvidenceSource.PROJECT_CONFIG, ComplianceEngineConstant.PLATFORM_IOS),
    /** SwiftPM 锁文件。 */
    SWIFT_PM("SWIFT_PM", EvidenceSource.PROJECT_CONFIG, ComplianceEngineConstant.PLATFORM_IOS),
    /** npm 依赖声明。 */
    NPM("NPM", EvidenceSource.PROJECT_CONFIG, ComplianceEngineConstant.PLATFORM_BOTH),
    /** Flutter 锁文件。 */
    FLUTTER("FLUTTER", EvidenceSource.PROJECT_CONFIG, ComplianceEngineConstant.PLATFORM_BOTH),
    /** Xcode 归档。 */
    XCARCHIVE("XCARCHIVE", EvidenceSource.BINARY, ComplianceEngineConstant.PLATFORM_IOS),
    /** npm 锁文件。 */
    NPM_LOCK("NPM_LOCK", EvidenceSource.PROJECT_CONFIG, ComplianceEngineConstant.PLATFORM_BOTH),
    /** Unity 包声明。 */
    UNITY_MANIFEST("UNITY_MANIFEST", EvidenceSource.PROJECT_CONFIG, ComplianceEngineConstant.PLATFORM_BOTH),
    /** Unity 包锁文件。 */
    UNITY_LOCK("UNITY_LOCK", EvidenceSource.PROJECT_CONFIG, ComplianceEngineConstant.PLATFORM_BOTH),
    /** 开发者问卷。 */
    FORM("FORM", EvidenceSource.QUESTIONNAIRE, ComplianceEngineConstant.PLATFORM_BOTH),
    /** 网站资源探测。 */
    WEB_RESOURCE("WEB_RESOURCE", EvidenceSource.WEB_PROBE, ComplianceEngineConstant.PLATFORM_BOTH),
    /** 授权商店后台。 */
    STORE_BACKEND("STORE_BACKEND", EvidenceSource.STORE_API, ComplianceEngineConstant.PLATFORM_BOTH),
    /** 公开商店页面。 */
    PUBLIC_LISTING("PUBLIC_LISTING", EvidenceSource.PUBLIC_STORE, ComplianceEngineConstant.PLATFORM_BOTH);

    @JsonValue
    private final String code;
    private final EvidenceSource source;
    private final String platform;
}
