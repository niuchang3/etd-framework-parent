package org.etd.compliance.engine.controller.dto;

import jakarta.validation.constraints.NotBlank;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.Data;

/** 合规预检扫描请求体（仅接收脱敏元数据与业务问卷，不接收原安装包）。 */
@Data
public class ScanRequestDTO {

    /** 目标平台：ios 或 android。 */
    @NotBlank(message = "platform 不能为空")
    private String platform;

    /** 输入方式：binary 或 config。 */
    private String inputMode = "config";

    /** 应用唯一标识（Bundle ID 或 Package Name）。 */
    @NotBlank(message = "appIdentifier 不能为空")
    private String appIdentifier;

    /** 应用版本号。 */
    private String appVersion;

    /** Android targetSdkVersion。 */
    private Integer targetSdkVersion;

    /** 开发者官网域名（用于在线探测 app-ads.txt 与 robots.txt）。 */
    private String developerDomain;

    /** 目标发行市场，如 ["US", "EEA", "UK"]，默认 ["GLOBAL"]。 */
    private List<String> targetMarkets = new ArrayList<String>();

    /** 是否已包含 Apple PrivacyInfo.xcprivacy 文件。 */
    private Boolean hasPrivacyManifest = Boolean.FALSE;

    /** Info.plist 或 AndroidManifest.xml 关键配置键值。 */
    private Map<String, String> manifestKeys = new HashMap<String, String>();

    /** iOS Entitlements 权限键列表。 */
    private List<String> entitlements = new ArrayList<String>();

    /** iOS 已配置的 SKAdNetworkIdentifier 列表。 */
    private List<String> skadnetworkIds = new ArrayList<String>();

    /** 原始依赖或框架标识（如 Framework/Pod/META-INF/pubspec/npm 名称，支持 name:version 或纯 name）。 */
    private List<String> rawDependencies = new ArrayList<String>();

    /** Google AdMob App ID。 */
    private String adMobAppId;

    /** 是否配置了 Google Consent Mode v2 全部 4 个默认键。 */
    private Boolean hasConsentModeV2Keys = Boolean.FALSE;

    /** Facebook SDK 自动事件上报开关状态。 */
    private Boolean facebookAutoLogAppEventsEnabled = Boolean.FALSE;

    /** 商品类型：DIGITAL_GOODS / PHYSICAL_GOODS / NONE。 */
    private String businessGoodsType = "NONE";

    /** 业务问卷：是否支持用户注册账号。 */
    private Boolean supportsAccountCreation = Boolean.FALSE;

    /** 业务问卷：是否已实现应用内+网页端账号删除流。 */
    private Boolean hasAccountDeletionFlow = Boolean.FALSE;

    /** 业务问卷：是否包含任何变现（付费/内购/广告）。 */
    private Boolean hasMonetization = Boolean.FALSE;

    /** 业务问卷：是否已完成 EU DSA 交易者核验。 */
    private Boolean hasDsaTraderVerified = Boolean.FALSE;

    /** 业务问卷：是否面向 13 岁以下儿童。 */
    private Boolean targetsChildrenUnder13 = Boolean.FALSE;

    /** 是否跳过在线域名探测（纯离线快速测试时可置为 true）。 */
    private Boolean skipDomainProbe = Boolean.FALSE;

    /** AndroidManifest.xml 中声明的全部 uses-permission 权限列表。 */
    private List<String> permissions = new ArrayList<String>();

    /** Android 是否开启了 android:debuggable=true。 */
    private Boolean debuggable = Boolean.FALSE;

    /** Android 是否开启了 android:usesCleartextTraffic=true。 */
    private Boolean usesCleartextTraffic = Boolean.FALSE;

    /** Android 是否开启了 android:allowBackup=true。 */
    private Boolean allowBackup = Boolean.FALSE;

    /** Android 包内 lib/ 检出的原生 ABI 架构列表（如 armeabi-v7a, arm64-v8a）。 */
    private List<String> nativeAbis = new ArrayList<String>();

    /** Android 包内是否包含原生 .so 动态库。 */
    private Boolean hasNativeSoLibs = Boolean.FALSE;

    /** iOS 是否开启了 NSAllowsArbitraryLoads=true（全局禁用 ATS）。 */
    private Boolean atsAllowsArbitraryLoads = Boolean.FALSE;

    /** iOS Info.plist 声明的 UIBackgroundModes 列表。 */
    private List<String> backgroundModes = new ArrayList<String>();

    /** iOS Info.plist 声明的 LSApplicationQueriesSchemes 列表。 */
    private List<String> querySchemes = new ArrayList<String>();

    /** 业务问卷：是否采用自动续费订阅模式。 */
    private Boolean hasSubscriptionModel = Boolean.FALSE;

    /** 业务问卷：是否已核验恢复购买按钮与 EULA 链接。 */
    private Boolean hasRestorePurchasesVerified = Boolean.FALSE;

    /** 是否已为美国区 Meta SDK 配置 Limited Data Use (LDU)。 */
    private Boolean metaLduEnabled = Boolean.FALSE;

    /** iOS 构建使用的 Xcode / iOS SDK 版本（来自 Info.plist 的 DTPlatformVersion 或 DTSDKName）。 */
    private String iosBuildSdkVersion;

    /** iOS PrivacyInfo.xcprivacy 中已声明的 Required Reason API 类别列表。 */
    private List<String> declaredRequiredReasonApis = new ArrayList<String>();

    /** 公开隐私政策页面 URL（用于 HTTPS 与 HTTP 200 可达性探测）。 */
    private String privacyPolicyUrl;

    /** 业务问卷：是否包含用户生成内容（UGC 社区/评论）或生成式 AI 内容。 */
    private Boolean hasUgcOrAiContent = Boolean.FALSE;

    /** 业务问卷：是否已实现应用内举报、拉黑与内容过滤审核机制。 */
    private Boolean hasContentModerationFlow = Boolean.FALSE;
}
