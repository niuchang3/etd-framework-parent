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

    /** iOS 主二进制静态扫描直接检出的 Required Reason API 类别列表（ITMS-91053）。 */
    private List<String> detectedRequiredReasonApis = new ArrayList<String>();

    /** iOS 主二进制引用敏感框架但 Info.plist 缺失的 Purpose String 键列表（ITMS-90683）。 */
    private List<String> missingPurposeStrings = new ArrayList<String>();

    /** 公开隐私政策页面 URL（用于 HTTPS 与 HTTP 200 可达性探测）。 */
    private String privacyPolicyUrl;

    /** 业务问卷：是否包含用户生成内容（UGC 社区/评论）或生成式 AI 内容。 */
    private Boolean hasUgcOrAiContent = Boolean.FALSE;

    /** 业务问卷：是否已实现应用内举报、拉黑与内容过滤审核机制。 */
    private Boolean hasContentModerationFlow = Boolean.FALSE;

    /** 客户端本地扫描检出的脱敏密钥泄露摘要（不含密钥原文，如 STRIPE_LIVE_KEY (assets/config.json)）。 */
    private List<String> detectedSecretTypes = new ArrayList<String>();

    /** AndroidManifest.xml 中未加权限保护的非入口 exported=true 组件列表。 */
    private List<String> unprotectedExportedComponents = new ArrayList<String>();

    /** Android 包是否使用了调试签名证书（CN=Android Debug）。 */
    private Boolean debugSigned = Boolean.FALSE;

    /** 包内残留的本地/内网测试接口地址列表（如 http://192.168.x.x 或 localhost）。 */
    private List<String> devEndpoints = new ArrayList<String>();

    /** ELF 真实字节解析检出的未满足 16 KB (0x4000) 对齐的 64 位 .so 文件列表。 */
    private List<String> unaligned16KbSoLibs = new ArrayList<String>();

    /** 是否同时探测官网 Universal Links / Android App Links 的 .well-known 配置文件。 */
    private Boolean checkDeepLinks = Boolean.FALSE;

    /** 商店提审标题与简介文案（选填，用于检测跨平台违禁词如 iOS 简介提及 Android）。 */
    private String storeDescriptionText;

    /** 特殊垂直行业声明，如 FINANCE_CRYPTO / HEALTH / LOOT_BOX。 */
    private List<String> verticalCategories = new ArrayList<String>();

    /** 包内注册的自定义 Deep Link URL Scheme 列表（如 myapp、fb123456）。 */
    private List<String> registeredUrlSchemes = new ArrayList<String>();

    /** 包内声明的 https App Links / Universal Links 域名列表。 */
    private List<String> appLinkHosts = new ArrayList<String>();

    /** Android 包内声明了 https 跳转但 intent-filter 未设置 android:autoVerify=true 的域名列表。 */
    private List<String> unverifiedHttpLinkHosts = new ArrayList<String>();

    /** 是否已为美国多州隐私（GPP / MSPA / CCPA）配置广告限制信号。 */
    private Boolean usPrivacySignalConfigured = Boolean.FALSE;

    /** 非 AdMob 广告平台（AppLovin/Unity/Pangle 等）检出的测试模式或测试 ID 残留列表。 */
    private List<String> adTestModeIndicators = new ArrayList<String>();

    /** iOS 是否仍使用已废弃的 StoreKit 1 API。 */
    private Boolean usesStoreKit1 = Boolean.FALSE;

    /** 是否已配置 App Store Server Notifications V2。 */
    private Boolean hasAssnV2Configured = Boolean.FALSE;

    /** 是否已向 Google Play 报备外部支付（User Choice Billing / External Offers API）。 */
    private Boolean hasGoogleExternalBillingDeclared = Boolean.FALSE;

    /** 欧盟/英国市场：集成三方支付时是否已开启原生强客户认证（SCA / EMV 3DS2）。 */
    private Boolean hasSca3ds2Verified = Boolean.FALSE;

    /** 中国大陆区：是否已完成工信部 App ICP 备案。 */
    private Boolean hasChinaIcpFiling = Boolean.FALSE;

    /** 是否为游戏类应用（用于中国大陆区版号等专项检查）。 */
    private Boolean isGameApp = Boolean.FALSE;

    /** 中国大陆区：游戏类应用是否已取得国家新闻出版署游戏版号（ISBN）。 */
    private Boolean hasChinaGameIsbn = Boolean.FALSE;

    /** 欧盟市场：是否已完成 EAA（欧洲无障碍法案）无障碍合规自查。 */
    private Boolean hasEaaAccessibilityChecked = Boolean.FALSE;

    /** iOS 包内未检出 _CodeSignature/CodeResources 的第三方 Framework 列表。 */
    private List<String> unsignedSdkFrameworks = new ArrayList<String>();

    /** iOS Info.plist 中声明的 NSBonjourServices 列表。 */
    private List<String> bonjourServices = new ArrayList<String>();

    /** 业务/包体特征：是否疑似纯 WebView 套壳应用（Guideline 4.2 风险）。 */
    private Boolean isWebViewWrapper = Boolean.FALSE;

    /** 业务问卷：若需登录，是否已准备好审核专用演示账号（Guideline 2.1）。 */
    private Boolean hasDemoAccountReady = Boolean.TRUE;

    /** iOS 业务问卷：是否确认仅在用户同意 ATT 后才采集 IDFA（Guideline 5.1.2）。 */
    private Boolean idfaCollectedAfterAtt = Boolean.TRUE;

    /** Android Manifest 中声明了 foregroundServiceType 的 Service 列表。 */
    private List<String> foregroundServiceTypes = new ArrayList<String>();

    /** Android Manifest 中是否存在未声明 foregroundServiceType 的 Service。 */
    private Boolean hasServiceMissingFgsType = Boolean.FALSE;

    /** Android 是否残留已废弃的 SafetyNet Attestation API。 */
    private Boolean usesDeprecatedSafetyNet = Boolean.FALSE;

    /** Android 是否存在锁定屏幕方向或 resizeableActivity=false（大屏/Edge-to-Edge 适配风险）。 */
    private Boolean locksOrientationOrNonResizable = Boolean.FALSE;

    /** 业务问卷：是否为新注册 Google Play 个人开发者账号（需 14 天 12 人封闭测试）。 */
    private Boolean isNewPersonalPlayAccount = Boolean.FALSE;

    /** iOS 最低部署目标版本（来自 Info.plist 的 MinimumOSVersion，如 13.0）。 */
    private String iosMinimumOsVersion;

    /** Apple 5.1.2(i)：集成第三方 AI 模型时是否已向用户明确披露并取得同意。 */
    private Boolean hasAiDataSharingDisclosure = Boolean.FALSE;

    /** Apple 5.1.1(v)：是否存在非核心账号功能强制登录且无游客模式的情况。 */
    private Boolean requiresLoginWithoutGuestMode = Boolean.FALSE;

    /** iOS AppIcon PNG 是否包含 Alpha 透明通道（触发 ITMS-90717 自动打回）。 */
    private Boolean iosIconHasAlphaChannel = Boolean.FALSE;

    /** Google Play：涉及敏感权限时是否已在申请前提供显式披露（Prominent Disclosure）弹窗。 */
    private Boolean hasProminentDisclosure = Boolean.FALSE;

    /** iOS 二进制检出的疑似私有 API 符号列表（ITMS-90338）。 */
    private List<String> detectedPrivateApiSymbols = new ArrayList<String>();

    /** 包内检出的模板残留/重复应用特征列表（Apple 4.3 / Play Spam）。 */
    private List<String> templateSpamIndicators = new ArrayList<String>();

    /** Apple 4.7：应用内是否嵌入 HTML5 小程序/小游戏或动态执行代码。 */
    private Boolean hasMiniAppsOrDynamicCode = Boolean.FALSE;

    /** Apple 4.7：是否已完成内嵌小程序的年龄分级与原生 API 隔离。 */
    private Boolean hasMiniAppComplianceReady = Boolean.FALSE;

    /** Apple Age Assurance：是否含约会/AI 伴侣/位置共享等 18+ 年龄验证内容。 */
    private Boolean hasAgeRestrictedContent = Boolean.FALSE;

    /** Apple Age Assurance：是否已接入 DeclaredAgeRange / 区域年龄验证。 */
    private Boolean hasAgeAssuranceReady = Boolean.FALSE;

    /** Google Play ASI 安全扫描检出的高危漏洞列表（WebView SSL/Zip Slip/AES-ECB 等）。 */
    private List<String> asiSecurityFindings = new ArrayList<String>();

    /** 安装包文件字节大小（用于校验 AAB/APK 基础模块 > 200 MB 限制）。 */
    private Long packageSizeBytes;

    /** 欧盟 AI Act：面向欧盟的 AI 应用是否已履行 AI 交互告知与合成内容标识义务。 */
    private Boolean hasEuAiActCompliance = Boolean.FALSE;

    /** 英国 UK AADC：面向英国可能涉及未成年人使用时是否已开启默认高隐私保护。 */
    private Boolean hasUkAadcCompliance = Boolean.FALSE;

    /** 美国华盛顿州 MHMDA：健康/健身类应用是否已提供独立健康隐私政策与明示同意。 */
    private Boolean hasWaMhmdaCompliance = Boolean.FALSE;

    /** 巴西 LGPD 隐私合规独立确认状态。 */
    private Boolean hasBrLgpdCompliance = Boolean.FALSE;

    /** 日本 APPI 隐私合规独立确认状态。 */
    private Boolean hasJpAppiCompliance = Boolean.FALSE;

    /** 东南亚（新加坡/泰国）PDPA 隐私合规独立确认状态。 */
    private Boolean hasSeaPdpaCompliance = Boolean.FALSE;

    /** 韩国 PIPA 隐私合规独立确认状态。 */
    private Boolean hasKrPipaCompliance = Boolean.FALSE;

    /** 印度 DPDP Act 隐私合规独立确认状态。 */
    private Boolean hasInDpdpCompliance = Boolean.FALSE;

    /** 沙特 PDPL 隐私与跨境传输合规独立确认状态。 */
    private Boolean hasSaPdplCompliance = Boolean.FALSE;

    /** X Developer Policy：是否已确认不将 X API 数据用于 AI 训练且遵守展示与同步删帖规范。 */
    private Boolean hasXDeveloperPolicyCompliance = Boolean.FALSE;
}
