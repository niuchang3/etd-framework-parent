package org.etd.compliance.engine.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.util.List;
import java.util.Map;
import lombok.Data;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;

/** 仅包含当前构建可供评估的事实。凭据、早期版本与未决冲突不得进入评估器。 */
@Data
public class ScanFacts {

    /** 目标平台：ios 或 android。 */
    private String platform;

    /** 输入方式：binary 或 config。 */
    private String inputMode = ComplianceEngineConstant.INPUT_MODE_CONFIG;

    /** 应用唯一标识（Bundle ID 或 Package Name）。 */
    private String appIdentifier;

    /** 应用版本号。 */
    private String appVersion;

    /** Android 清单声明的 versionCode。 */
    private Integer androidVersionCode;

    /** Android 清单声明的最低系统 API 等级。 */
    private Integer androidMinSdkVersion;

    /** iOS CFBundleVersion 构建编号，不用短版本号补充。 */
    private String iosBuildNumber;

    /** 应用显示名称（来自 AndroidManifest android:label 或 iOS CFBundleDisplayName）。 */
    private String appDisplayName;

    /** 商店提审标题（选填，用于检测第三方商标冒充与标题违禁营销词）。 */
    private String storeTitle;

    /** Android targetSdkVersion。 */
    private Integer targetSdkVersion;

    /** 开发者官网域名（用于在线探测 app-ads.txt 与 robots.txt）。 */
    private String developerDomain;

    /** 目标发行市场，如 ["US", "EEA", "UK"]。未填写时，区域限定规则的适用性未知。 */
    private List<String> targetMarkets;

    /** 是否已包含 Apple PrivacyInfo.xcprivacy 文件。 */
    private Boolean hasPrivacyManifest;

    /** Info.plist 或 AndroidManifest.xml 关键配置键值。 */
    private Map<String, String> manifestKeys;

    /** iOS Entitlements 权限键列表。 */
    private List<String> entitlements;

    /** iOS 已配置的 SKAdNetworkIdentifier 列表。 */
    private List<String> skadnetworkIds;

    /** 原始依赖或框架标识（如 Framework/Pod/META-INF/pubspec/npm 名称，支持 name:version 或纯 name）。 */
    private List<String> rawDependencies;
    /** 框架相对路径到清单文件的映射，空字符串表示该目录未发现直接清单。 */
    private Map<String, String> sdkManifestFiles;

    /** Google AdMob App ID。 */
    private String adMobAppId;

    /** 是否配置了 Google Consent Mode v2 全部 4 个默认键。 */
    private Boolean hasConsentModeV2Keys;

    /** Facebook SDK 自动事件上报开关状态。 */
    private Boolean facebookAutoLogAppEventsEnabled;

    /** 商品类型：DIGITAL_GOODS / PHYSICAL_GOODS / NONE。 */
    private String businessGoodsType;

    /** 业务问卷：是否支持用户注册账号。 */
    private Boolean supportsAccountCreation;

    /** 业务问卷：是否支持从应用内发起账号删除。 */
    private Boolean hasAccountDeletionFlow;

    /** 业务问卷：是否包含任何变现（付费/内购/广告）。 */
    private Boolean hasMonetization;

    /** 业务问卷：是否已完成 EU DSA 交易者核验。 */
    private Boolean hasDsaTraderVerified;

    /** 业务问卷：是否面向 13 岁以下儿童。 */
    private Boolean targetsChildrenUnder13;

    /** AndroidManifest.xml 中声明的全部 uses-permission 权限列表。 */
    private List<String> permissions;

    /** Android 是否开启了 android:debuggable=true。 */
    private Boolean debuggable;

    /** Android 是否开启了 android:usesCleartextTraffic=true。 */
    private Boolean usesCleartextTraffic;

    /** Android 是否开启了 android:allowBackup=true。 */
    private Boolean allowBackup;

    /** Android 包内 lib/ 检出的原生 ABI 架构列表（如 armeabi-v7a, arm64-v8a）。 */
    private List<String> nativeAbis;

    /** Android 包内是否包含原生 .so 动态库。 */
    private Boolean hasNativeSoLibs;

    /** iOS 是否开启了 NSAllowsArbitraryLoads=true（全局禁用 ATS）。 */
    private Boolean atsAllowsArbitraryLoads;

    /** iOS Info.plist 声明的 UIBackgroundModes 列表。 */
    private List<String> backgroundModes;

    /** iOS Info.plist 声明的 LSApplicationQueriesSchemes 列表。 */
    private List<String> querySchemes;

    /** 是否使用第三方登录建立或验证应用主账号。 */
    private Boolean usesThirdPartyPrimaryLogin;
    /** 是否已核实符合 Apple 4.8 登录例外。 */
    private Boolean hasAppleLoginException;
    /** 是否提供符合 4.8 全部条件的等效登录方式。 */
    private Boolean hasEquivalentLogin;
    /** 是否必须访问网页才能完成账号删除。 */
    private Boolean usesWebAccountDeletion;
    /** 本次送审是否包含需核对的内购或订阅。 */
    private Boolean hasIapInRelease;
    /** 开发者明确关联本次构建的内购商品编号。 */
    private List<String> reviewIapProductIds;
    /** 业务问卷：是否采用自动续费订阅模式。 */
    private Boolean hasSubscriptionModel;

    /** 业务问卷：是否已核验恢复购买按钮与 EULA 链接。 */
    private Boolean hasRestorePurchasesVerified;

    /** 是否已为美国区 Meta SDK 配置 Limited Data Use (LDU)。 */
    private Boolean metaLduEnabled;

    /** iOS 构建使用的 Xcode / iOS SDK 版本（来自 Info.plist 的 DTPlatformVersion 或 DTSDKName）。 */
    private String iosBuildSdkVersion;

    /** iOS PrivacyInfo.xcprivacy 中已声明的 Required Reason API 类别列表。 */
    private List<String> declaredRequiredReasonApis;

    /** iOS 主二进制静态扫描直接检出的 Required Reason API 类别列表（ITMS-91053）。 */
    private List<String> detectedRequiredReasonApis;

    /** iOS 主二进制引用敏感框架但 Info.plist 缺失的 Purpose String 键列表（ITMS-90683）。 */
    private List<String> missingPurposeStrings;

    /** 公开隐私政策页面 URL（用于 HTTPS 与 HTTP 200 可达性探测）。 */
    private String privacyPolicyUrl;

    /** 业务问卷：是否包含用户生成内容（UGC 社区/评论）或生成式 AI 内容。 */
    private Boolean hasUgcOrAiContent;

    /** 业务问卷：是否已实现应用内举报、拉黑与内容过滤审核机制。 */
    private Boolean hasContentModerationFlow;

    /** 客户端本地扫描检出的脱敏密钥泄露摘要（不含密钥原文，如 STRIPE_LIVE_KEY (assets/config.json)）。 */
    private List<String> detectedSecretTypes;

    /** AndroidManifest.xml 中未加权限保护的非入口 exported=true 组件列表。 */
    private List<String> unprotectedExportedComponents;

    /** Android 包是否使用了调试签名证书（CN=Android Debug）。 */
    private Boolean debugSigned;

    /** 包内残留的本地/内网测试接口地址列表（如 http://192.168.x.x 或 localhost）。 */
    private List<String> devEndpoints;

    /** ELF 真实字节解析检出的未满足 16 KB (0x4000) 对齐的 64 位 .so 文件列表。 */
    private List<String> unaligned16KbSoLibs;

    /** 商店提审标题与简介文案（选填，用于检测跨平台违禁词如 iOS 简介提及 Android）。 */
    private String storeDescriptionText;

    /** 特殊垂直行业声明，如 FINANCE_CRYPTO / HEALTH / LOOT_BOX。 */
    private List<String> verticalCategories;

    /** 包内注册的自定义 Deep Link URL Scheme 列表（如 myapp、fb123456）。 */
    private List<String> registeredUrlSchemes;

    /** 包内声明的 https App Links / Universal Links 域名列表。 */
    private List<String> appLinkHosts;

    /** Android 包内声明了 https 跳转但 intent-filter 未设置 android:autoVerify=true 的域名列表。 */
    private List<String> unverifiedHttpLinkHosts;

    /** 是否已为美国多州隐私（GPP / MSPA / CCPA）配置广告限制信号。 */
    private Boolean usPrivacySignalConfigured;

    /** 是否已核对本次发行市场适用的 X Ads 限制数据使用及同意信号。 */
    private Boolean hasXAdsPrivacySignals;

    /** 非 AdMob 广告平台（AppLovin/Unity/Pangle 等）检出的测试模式或测试 ID 残留列表。 */
    private List<String> adTestModeIndicators;

    /** iOS 是否仍使用已废弃的 StoreKit 1 API。 */
    private Boolean usesStoreKit1;

    /** 是否已配置 App Store Server Notifications V2。 */
    private Boolean hasAssnV2Configured;

    /** 是否已向 Google Play 报备外部支付（User Choice Billing / External Offers API）。 */
    private Boolean hasGoogleExternalBillingDeclared;

    /** 欧盟/英国市场：集成三方支付时是否已开启原生强客户认证（SCA / EMV 3DS2）。 */
    private Boolean hasSca3ds2Verified;

    /** 欧盟市场：是否已完成 EAA（欧洲无障碍法案）无障碍合规自查。 */
    private Boolean hasEaaAccessibilityChecked;

    /** iOS 包内未检出 _CodeSignature/CodeResources 的第三方 Framework 列表。 */
    private List<String> unsignedSdkFrameworks;

    /** iOS Info.plist 中声明的 NSBonjourServices 列表。 */
    private List<String> bonjourServices;

    /** 业务/包体特征：是否疑似纯 WebView 套壳应用（Guideline 4.2 风险）。 */
    private Boolean isWebViewWrapper;

    /** 业务问卷：若需登录，是否已准备好审核专用演示账号（Guideline 2.1）。 */
    private Boolean hasDemoAccountReady;

    /** iOS 业务问卷：是否确认仅在用户同意 ATT 后才采集 IDFA（Guideline 5.1.2）。 */
    private Boolean idfaCollectedAfterAtt;

    /** Android Manifest 中声明了 foregroundServiceType 的 Service 列表。 */
    private List<String> foregroundServiceTypes;

    /** Android Manifest 中是否存在未声明 foregroundServiceType 的 Service。 */
    private Boolean hasServiceMissingFgsType;

    /** Android 是否残留已废弃的 SafetyNet Attestation API。 */
    private Boolean usesDeprecatedSafetyNet;

    /** Android 是否存在锁定屏幕方向或 resizeableActivity=false（大屏/Edge-to-Edge 适配风险）。 */
    private Boolean locksOrientationOrNonResizable;

    /** 业务问卷：是否为新注册 Google Play 个人开发者账号（需 14 天 12 人封闭测试）。 */
    private Boolean isNewPersonalPlayAccount;

    /** iOS 最低部署目标版本（来自 Info.plist 的 MinimumOSVersion，如 13.0）。 */
    private String iosMinimumOsVersion;

    /** Apple 5.1.2(i)：集成第三方 AI 模型时是否已向用户明确披露并取得同意。 */
    private Boolean hasAiDataSharingDisclosure;

    /** Apple 5.1.1(v)：是否存在非核心账号功能强制登录且无游客模式的情况。 */
    private Boolean requiresLoginWithoutGuestMode;

    /** iOS AppIcon PNG 是否包含 Alpha 透明通道（触发 ITMS-90717 自动打回）。 */
    private Boolean iosIconHasAlphaChannel;

    /** Google Play：涉及敏感权限时是否已在申请前提供显式披露（Prominent Disclosure）弹窗。 */
    private Boolean hasProminentDisclosure;

    /** iOS 二进制检出的疑似私有 API 符号列表（ITMS-90338）。 */
    private List<String> detectedPrivateApiSymbols;

    /** 包内检出的模板残留/重复应用特征列表（Apple 4.3 / Play Spam）。 */
    private List<String> templateSpamIndicators;

    /** Apple 4.7：应用内是否嵌入 HTML5 小程序/小游戏或动态执行代码。 */
    private Boolean hasMiniAppsOrDynamicCode;

    /** Apple 4.7：是否已完成内嵌小程序的年龄分级与原生 API 隔离。 */
    private Boolean hasMiniAppComplianceReady;

    /** Apple Age Assurance：是否含约会/AI 伴侣/位置共享等 18+ 年龄验证内容。 */
    private Boolean hasAgeRestrictedContent;

    /** Apple Age Assurance：是否已接入 DeclaredAgeRange / 区域年龄验证。 */
    private Boolean hasAgeAssuranceReady;

    /** Google Play ASI 安全扫描检出的高危漏洞列表（WebView SSL/Zip Slip/AES-ECB 等）。 */
    private List<String> asiSecurityFindings;

    /** Google Play 基础模块压缩下载量（字节）。 */
    private Long baseModuleDownloadBytes;
    /** 本地安装包文件大小，不能用作基础模块下载量。 */
    private Long packageSizeBytes;

    /** 欧盟 AI Act：面向欧盟的 AI 应用是否已履行 AI 交互告知与合成内容标识义务。 */
    private Boolean hasEuAiActCompliance;

    /** 英国 UK AADC：面向英国可能涉及未成年人使用时是否已开启默认高隐私保护。 */
    private Boolean hasUkAadcCompliance;

    /** 美国华盛顿州 MHMDA：健康/健身类应用是否已提供独立健康隐私政策与明示同意。 */
    private Boolean hasWaMhmdaCompliance;

    /** 巴西 LGPD 隐私合规独立确认状态。 */
    private Boolean hasBrLgpdCompliance;

    /** 日本 APPI 隐私合规独立确认状态。 */
    private Boolean hasJpAppiCompliance;

    /** 东南亚（新加坡/泰国）PDPA 隐私合规独立确认状态。 */
    private Boolean hasSeaPdpaCompliance;

    /** 韩国 PIPA 隐私合规独立确认状态。 */
    private Boolean hasKrPipaCompliance;

    /** 印度 DPDP Act 隐私合规独立确认状态。 */
    private Boolean hasInDpdpCompliance;

    /** 沙特 PDPL 隐私与跨境传输合规独立确认状态。 */
    private Boolean hasSaPdplCompliance;

    /** X Developer Policy：是否已确认不将 X API 数据用于 AI 训练且遵守展示与同步删帖规范。 */
    private Boolean hasXDeveloperPolicyCompliance;

    /** 客户端 IPA/APK/AAB 解析检出的结构化二进制与清单风险标记列表（格式：FLAG_CODE 或 FLAG_CODE:detail）。 */
    private List<String> binaryHygieneFlags;

    /** 加拿大 PIPEDA / 魁北克 Law 25 隐私合规确认状态。 */
    private Boolean hasCaPipedaCompliance;

    /** 澳大利亚 Privacy Act / APP 隐私合规确认状态。 */
    private Boolean hasAuPrivacyActCompliance;

    /** 阿联酋（UAE）联邦 PDPL 隐私合规确认状态。 */
    private Boolean hasAePdplCompliance;

    /** 瑞士 revFADP 隐私合规确认状态。 */
    private Boolean hasChFadpCompliance;

    /** 美国多州 Global Privacy Control (GPC) 退出追踪信号支持确认状态。 */
    private Boolean hasUsGpcSignalSupport;

    /** 英国 Online Safety Act（UGC/社交未成年人保护与非法内容治理）确认状态。 */
    private Boolean hasUkOnlineSafetyCompliance;

    /** 欧盟 EU Data Act 数据可携带与切换合规确认状态。 */
    private Boolean hasEuDataActCompliance;

    /** Google Play 2025 CSAE（儿童性虐待与剥削防制标准）确认状态。 */
    private Boolean hasPlayCsaeCompliance;

    /** Apple 1.3 Kids 分类外链与商业行为家长门控（Parental Gate）确认状态。 */
    private Boolean hasParentalGateVerified;

    /** Apple 3.1.1 / Play 抽卡/盲盒概率公示确认状态。 */
    private Boolean hasLootBoxOddsDisclosed;

    /** 订阅周期、免费试用转正价格与便捷退订说明透明化确认状态。 */
    private Boolean hasSubscriptionCancelTransparency;

    /** 后台定位耗电提示与系统可见状态指示器确认状态。 */
    private Boolean hasBackgroundLocationDisclaimer;

    /** Google Play Data Safety 表单与包内第三方 SDK 一致性确认状态。 */
    private Boolean hasPlayDataSafetySynced;

    /** App Store Privacy Nutrition Label 与 PrivacyInfo.xcprivacy 一致性确认状态。 */
    private Boolean hasAppleNutritionLabelSynced;

    /** 付费/变现应用退款政策与账单支持入口确认状态。 */
    private Boolean hasRefundPolicyUrlReady;

    /** 广告体验合规（无冷启动突发插屏、激励视频明示奖励）确认状态。 */
    private Boolean hasAdExperiencePolicyVerified;

    /** Google Play Families 混合受众中立年龄筛选界面确认状态。 */
    private Boolean hasPlayFamiliesAgeScreen;

    /** 加密货币交易所牌照与禁止端侧挖矿合规确认状态。 */
    private Boolean hasCryptoLicenseVerified;

    /** 金融/借贷应用最高 APR 与还款周期（>=60 天）披露确认状态。 */
    private Boolean hasFinancialAprDisclosed;

    /** 健康/医疗应用非医疗器械免责声明与监管认证确认状态。 */
    private Boolean hasMedicalDisclaimerReady;

    /** 支持账号体系的应用是否已提供网页端（Web URL）账号删除入口。 */
    private Boolean hasAccountDeletionWebUrl;

    /** 开发者主体/公司名称（选填，用于 DDA 11.4 隐私政策正文一致性校验）。 */
    private String developerEntityName;

    /** 开发者公开联系邮箱（选填，用于 DDA 11.4 隐私政策正文一致性校验）。 */
    private String developerContactEmail;

    /** 广告投放落地页 URL（选填，用于探测跳转链路、Cloaking 风险与必备条款）。 */
    private String adLandingPageUrl;

    /** 广告投放文案文本（选填，用于检测绝对化承诺与个人特征攻击等违禁词）。 */
    private String adCopyText;

    /** App Store 必填技术支持页面 URL（Guideline 1.5 在线可达性探测）。 */
    private String supportUrl;

    /** Apple 2.1(b)：是否已核实本次内购或订阅的提交要求和审核状态。 */
    private Boolean hasIapProductsSubmittedVerified;

    /** Apple 4.5.4：是否将开启推送通知作为使用 App 的强制前提条件。 */
    private Boolean requiresPushNotificationToUse;

    /** Apple 5.1.1(ii)：用户拒绝非必要系统权限后是否强制阻断或无“暂不”按钮。 */
    private Boolean blocksAppWhenPermissionDenied;

    /** Apple 2.4.1：是否声明支持 iPad（含 Universal App）。 */
    private Boolean declaresIpadSupport;

    /** Apple 2.4.1：是否已完成 iPad 大屏布局与横竖屏适配核验。 */
    private Boolean hasIpadLayoutVerified;

    /** Google Play 订阅：是否已正确接入 Account Hold / Pause / Grace Period 状态同步。 */
    private Boolean hasPlayAccountHoldVerified;

    /** Apple 1.1.7 / Google Ratings & Deceptive Ads：是否存在诱导好评换奖励、拦截差评或欺骗性广告行为。 */
    private Boolean hasIncentivizedReviewOrDeceptiveAds;

    /** 扫描开关独立于业务事实。 */
    private Boolean skipDomainProbe;

    /** 是否执行深链探测。 */
    private Boolean checkDeepLinks;

    /** 本次扫描的来源及归并结果，按规则关联到报告。 */
    @JsonIgnore
    private final EvidenceIndex evidence = new EvidenceIndex();
}
