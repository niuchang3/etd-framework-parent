package org.etd.compliance.engine.constant;

import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 证据字段白名单。客户端只能提交支持的业务事实，禁止将采集凭据作为证据。 */
@Getter
@RequiredArgsConstructor
public enum EvidenceCode {
    /** Android 清单声明的构建版本号，独立于 versionName。 */
    ANDROID_VERSION_CODE("androidVersionCode", EvidenceKind.INTEGER),
    /** Android 清单声明的最低系统 API 等级。 */
    ANDROID_MIN_SDK_VERSION("androidMinSdkVersion", EvidenceKind.INTEGER),
    /** iOS CFBundleVersion 构建编号，保留分段和开发后缀。 */
    IOS_BUILD_NUMBER("iosBuildNumber", EvidenceKind.TEXT),
    /** 应用显示名称（来自 AndroidManifest android:label 或 iOS CFBundleDisplayName）。 */
    APP_DISPLAY_NAME("appDisplayName", EvidenceKind.TEXT),
    /** 商店提审标题（选填，用于检测第三方商标冒充与标题违禁营销词）。 */
    STORE_TITLE("storeTitle", EvidenceKind.TEXT),
    /** Android targetSdkVersion。 */
    TARGET_SDK_VERSION("targetSdkVersion", EvidenceKind.INTEGER),
    /** 开发者官网域名（用于在线探测 app-ads.txt 与 robots.txt）。 */
    DEVELOPER_DOMAIN("developerDomain", EvidenceKind.TEXT),
    /** 目标发行市场，如 ["US", "EEA", "UK"]。未填写时，区域限定规则的适用性未知。 */
    TARGET_MARKETS("targetMarkets", EvidenceKind.STRINGS),
    /** 是否已包含 Apple PrivacyInfo.xcprivacy 文件。 */
    HAS_PRIVACY_MANIFEST("hasPrivacyManifest", EvidenceKind.FLAG),
    /** Info.plist 或 AndroidManifest.xml 关键配置键值。 */
    MANIFEST_KEYS("manifestKeys", EvidenceKind.KEYS),
    /** iOS Entitlements 权限键列表。 */
    ENTITLEMENTS("entitlements", EvidenceKind.STRINGS),
    /** iOS 已配置的 SKAdNetworkIdentifier 列表。 */
    SKADNETWORK_IDS("skadnetworkIds", EvidenceKind.STRINGS),
    /** 原始依赖或框架标识（如 Framework/Pod/META-INF/pubspec/npm 名称，支持 name:version 或纯 name）。 */
    /** 仅记录当前 IPA 内实际观测到的框架目录及其直接清单路径。 */
    SDK_MANIFEST_FILES("sdkManifestFiles", EvidenceKind.KEYS),
    RAW_DEPENDENCIES("rawDependencies", EvidenceKind.STRINGS),
    /** Google AdMob App ID。 */
    AD_MOB_APP_ID("adMobAppId", EvidenceKind.TEXT),
    /** 是否配置了 Google Consent Mode v2 全部 4 个默认键。 */
    HAS_CONSENT_MODE_V2_KEYS("hasConsentModeV2Keys", EvidenceKind.FLAG),
    /** Facebook SDK 自动事件上报开关状态。 */
    FACEBOOK_AUTO_LOG_APP_EVENTS_ENABLED("facebookAutoLogAppEventsEnabled", EvidenceKind.FLAG),
    /** 商品类型：DIGITAL_GOODS / PHYSICAL_GOODS / NONE。 */
    BUSINESS_GOODS_TYPE("businessGoodsType", EvidenceKind.TEXT),
    /** 业务问卷：是否支持用户注册账号。 */
    SUPPORTS_ACCOUNT_CREATION("supportsAccountCreation", EvidenceKind.FLAG),
    /** 业务问卷：是否支持从应用内发起账号删除。 */
    HAS_ACCOUNT_DELETION_FLOW("hasAccountDeletionFlow", EvidenceKind.FLAG),
    /** 业务问卷：是否包含任何变现（付费/内购/广告）。 */
    HAS_MONETIZATION("hasMonetization", EvidenceKind.FLAG),
    /** 业务问卷：是否已完成 EU DSA 交易者核验。 */
    HAS_DSA_TRADER_VERIFIED("hasDsaTraderVerified", EvidenceKind.FLAG),
    /** 业务问卷：是否面向 13 岁以下儿童。 */
    TARGETS_CHILDREN_UNDER13("targetsChildrenUnder13", EvidenceKind.FLAG),
    /** AndroidManifest.xml 中声明的全部 uses-permission 权限列表。 */
    PERMISSIONS("permissions", EvidenceKind.STRINGS),
    /** Android 是否开启了 android:debuggable=true。 */
    DEBUGGABLE("debuggable", EvidenceKind.FLAG),
    /** Android 是否开启了 android:usesCleartextTraffic=true。 */
    USES_CLEARTEXT_TRAFFIC("usesCleartextTraffic", EvidenceKind.FLAG),
    /** Android 是否开启了 android:allowBackup=true。 */
    ALLOW_BACKUP("allowBackup", EvidenceKind.FLAG),
    /** Android 包内 lib/ 检出的原生 ABI 架构列表（如 armeabi-v7a, arm64-v8a）。 */
    NATIVE_ABIS("nativeAbis", EvidenceKind.STRINGS),
    /** Android 包内是否包含原生 .so 动态库。 */
    HAS_NATIVE_SO_LIBS("hasNativeSoLibs", EvidenceKind.FLAG),
    /** iOS 是否开启了 NSAllowsArbitraryLoads=true（全局禁用 ATS）。 */
    ATS_ALLOWS_ARBITRARY_LOADS("atsAllowsArbitraryLoads", EvidenceKind.FLAG),
    /** iOS Info.plist 声明的 UIBackgroundModes 列表。 */
    BACKGROUND_MODES("backgroundModes", EvidenceKind.STRINGS),
    /** iOS Info.plist 声明的 LSApplicationQueriesSchemes 列表。 */
    QUERY_SCHEMES("querySchemes", EvidenceKind.STRINGS),
    USES_THIRD_PARTY_PRIMARY_LOGIN("usesThirdPartyPrimaryLogin", EvidenceKind.FLAG),
    HAS_APPLE_LOGIN_EXCEPTION("hasAppleLoginException", EvidenceKind.FLAG),
    HAS_EQUIVALENT_LOGIN("hasEquivalentLogin", EvidenceKind.FLAG),
    USES_WEB_ACCOUNT_DELETION("usesWebAccountDeletion", EvidenceKind.FLAG),
    HAS_IAP_IN_RELEASE("hasIapInRelease", EvidenceKind.FLAG),
    REVIEW_IAP_PRODUCT_IDS("reviewIapProductIds", EvidenceKind.STRINGS),
    /** 业务问卷：是否采用自动续费订阅模式。 */
    HAS_SUBSCRIPTION_MODEL("hasSubscriptionModel", EvidenceKind.FLAG),
    /** 业务问卷：是否已核验恢复购买按钮与 EULA 链接。 */
    HAS_RESTORE_PURCHASES_VERIFIED("hasRestorePurchasesVerified", EvidenceKind.FLAG),
    /** 是否已为美国区 Meta SDK 配置 Limited Data Use (LDU)。 */
    META_LDU_ENABLED("metaLduEnabled", EvidenceKind.FLAG),
    /** iOS 构建使用的 Xcode / iOS SDK 版本（来自 Info.plist 的 DTPlatformVersion 或 DTSDKName）。 */
    IOS_BUILD_SDK_VERSION("iosBuildSdkVersion", EvidenceKind.TEXT),
    /** iOS PrivacyInfo.xcprivacy 中已声明的 Required Reason API 类别列表。 */
    DECLARED_REQUIRED_REASON_APIS("declaredRequiredReasonApis", EvidenceKind.STRINGS),
    /** iOS 主二进制静态扫描直接检出的 Required Reason API 类别列表（ITMS-91053）。 */
    DETECTED_REQUIRED_REASON_APIS("detectedRequiredReasonApis", EvidenceKind.STRINGS),
    /** iOS 主二进制引用敏感框架但 Info.plist 缺失的 Purpose String 键列表（ITMS-90683）。 */
    MISSING_PURPOSE_STRINGS("missingPurposeStrings", EvidenceKind.STRINGS),
    /** 公开隐私政策页面 URL（用于 HTTPS 与 HTTP 200 可达性探测）。 */
    PRIVACY_POLICY_URL("privacyPolicyUrl", EvidenceKind.TEXT),
    /** 业务问卷：是否包含用户生成内容（UGC 社区/评论）或生成式 AI 内容。 */
    HAS_UGC_OR_AI_CONTENT("hasUgcOrAiContent", EvidenceKind.FLAG),
    /** 业务问卷：是否已实现应用内举报、拉黑与内容过滤审核机制。 */
    HAS_CONTENT_MODERATION_FLOW("hasContentModerationFlow", EvidenceKind.FLAG),
    /** 客户端本地扫描检出的脱敏密钥泄露摘要（不含密钥原文，如 STRIPE_LIVE_KEY (assets/config.json)）。 */
    DETECTED_SECRET_TYPES("detectedSecretTypes", EvidenceKind.STRINGS),
    /** AndroidManifest.xml 中未加权限保护的非入口 exported=true 组件列表。 */
    UNPROTECTED_EXPORTED_COMPONENTS("unprotectedExportedComponents", EvidenceKind.STRINGS),
    /** Android 包是否使用了调试签名证书（CN=Android Debug）。 */
    DEBUG_SIGNED("debugSigned", EvidenceKind.FLAG),
    /** 包内残留的本地/内网测试接口地址列表（如 http://192.168.x.x 或 localhost）。 */
    DEV_ENDPOINTS("devEndpoints", EvidenceKind.STRINGS),
    /** ELF 真实字节解析检出的未满足 16 KB (0x4000) 对齐的 64 位 .so 文件列表。 */
    UNALIGNED16_KB_SO_LIBS("unaligned16KbSoLibs", EvidenceKind.STRINGS),
    /** 商店提审标题与简介文案（选填，用于检测跨平台违禁词如 iOS 简介提及 Android）。 */
    STORE_DESCRIPTION_TEXT("storeDescriptionText", EvidenceKind.TEXT),
    /** 特殊垂直行业声明，如 FINANCE_CRYPTO / HEALTH / LOOT_BOX。 */
    VERTICAL_CATEGORIES("verticalCategories", EvidenceKind.STRINGS),
    /** 包内注册的自定义 Deep Link URL Scheme 列表（如 myapp、fb123456）。 */
    REGISTERED_URL_SCHEMES("registeredUrlSchemes", EvidenceKind.STRINGS),
    /** 包内声明的 https App Links / Universal Links 域名列表。 */
    APP_LINK_HOSTS("appLinkHosts", EvidenceKind.STRINGS),
    /** Android 包内声明了 https 跳转但 intent-filter 未设置 android:autoVerify=true 的域名列表。 */
    UNVERIFIED_HTTP_LINK_HOSTS("unverifiedHttpLinkHosts", EvidenceKind.STRINGS),
    /** 是否已为美国多州隐私（GPP / MSPA / CCPA）配置广告限制信号。 */
    US_PRIVACY_SIGNAL_CONFIGURED("usPrivacySignalConfigured", EvidenceKind.FLAG),
    /** 是否已核对本次发行市场适用的 X Ads 限制数据使用及同意信号。 */
    HAS_X_ADS_PRIVACY_SIGNALS("hasXAdsPrivacySignals", EvidenceKind.FLAG),
    /** 非 AdMob 广告平台（AppLovin/Unity/Pangle 等）检出的测试模式或测试 ID 残留列表。 */
    AD_TEST_MODE_INDICATORS("adTestModeIndicators", EvidenceKind.STRINGS),
    /** iOS 是否仍使用已废弃的 StoreKit 1 API。 */
    USES_STORE_KIT1("usesStoreKit1", EvidenceKind.FLAG),
    /** 是否已配置 App Store Server Notifications V2。 */
    HAS_ASSN_V2_CONFIGURED("hasAssnV2Configured", EvidenceKind.FLAG),
    /** 是否已向 Google Play 报备外部支付（User Choice Billing / External Offers API）。 */
    HAS_GOOGLE_EXTERNAL_BILLING_DECLARED("hasGoogleExternalBillingDeclared", EvidenceKind.FLAG),
    /** 欧盟/英国市场：集成三方支付时是否已开启原生强客户认证（SCA / EMV 3DS2）。 */
    HAS_SCA3DS2_VERIFIED("hasSca3ds2Verified", EvidenceKind.FLAG),
    /** 欧盟市场：是否已完成 EAA（欧洲无障碍法案）无障碍合规自查。 */
    HAS_EAA_ACCESSIBILITY_CHECKED("hasEaaAccessibilityChecked", EvidenceKind.FLAG),
    /** iOS 包内未检出 _CodeSignature/CodeResources 的第三方 Framework 列表。 */
    UNSIGNED_SDK_FRAMEWORKS("unsignedSdkFrameworks", EvidenceKind.STRINGS),
    /** iOS Info.plist 中声明的 NSBonjourServices 列表。 */
    BONJOUR_SERVICES("bonjourServices", EvidenceKind.STRINGS),
    /** 业务/包体特征：是否疑似纯 WebView 套壳应用（Guideline 4.2 风险）。 */
    IS_WEB_VIEW_WRAPPER("isWebViewWrapper", EvidenceKind.FLAG),
    /** 业务问卷：若需登录，是否已准备好审核专用演示账号（Guideline 2.1）。 */
    HAS_DEMO_ACCOUNT_READY("hasDemoAccountReady", EvidenceKind.FLAG),
    /** iOS 业务问卷：是否确认仅在用户同意 ATT 后才采集 IDFA（Guideline 5.1.2）。 */
    IDFA_COLLECTED_AFTER_ATT("idfaCollectedAfterAtt", EvidenceKind.FLAG),
    /** Android Manifest 中声明了 foregroundServiceType 的 Service 列表。 */
    FOREGROUND_SERVICE_TYPES("foregroundServiceTypes", EvidenceKind.STRINGS),
    /** Android Manifest 中是否存在未声明 foregroundServiceType 的 Service。 */
    HAS_SERVICE_MISSING_FGS_TYPE("hasServiceMissingFgsType", EvidenceKind.FLAG),
    /** Android 是否残留已废弃的 SafetyNet Attestation API。 */
    USES_DEPRECATED_SAFETY_NET("usesDeprecatedSafetyNet", EvidenceKind.FLAG),
    /** Android 是否存在锁定屏幕方向或 resizeableActivity=false（大屏/Edge-to-Edge 适配风险）。 */
    LOCKS_ORIENTATION_OR_NON_RESIZABLE("locksOrientationOrNonResizable", EvidenceKind.FLAG),
    /** 业务问卷：是否为新注册 Google Play 个人开发者账号（需 14 天 12 人封闭测试）。 */
    IS_NEW_PERSONAL_PLAY_ACCOUNT("isNewPersonalPlayAccount", EvidenceKind.FLAG),
    /** iOS 最低部署目标版本（来自 Info.plist 的 MinimumOSVersion，如 13.0）。 */
    IOS_MINIMUM_OS_VERSION("iosMinimumOsVersion", EvidenceKind.TEXT),
    /** Apple 5.1.2(i)：集成第三方 AI 模型时是否已向用户明确披露并取得同意。 */
    HAS_AI_DATA_SHARING_DISCLOSURE("hasAiDataSharingDisclosure", EvidenceKind.FLAG),
    /** Apple 5.1.1(v)：是否存在非核心账号功能强制登录且无游客模式的情况。 */
    REQUIRES_LOGIN_WITHOUT_GUEST_MODE("requiresLoginWithoutGuestMode", EvidenceKind.FLAG),
    /** iOS AppIcon PNG 是否包含 Alpha 透明通道（触发 ITMS-90717 自动打回）。 */
    IOS_ICON_HAS_ALPHA_CHANNEL("iosIconHasAlphaChannel", EvidenceKind.FLAG),
    /** Google Play：涉及敏感权限时是否已在申请前提供显式披露（Prominent Disclosure）弹窗。 */
    HAS_PROMINENT_DISCLOSURE("hasProminentDisclosure", EvidenceKind.FLAG),
    /** iOS 二进制检出的疑似私有 API 符号列表（ITMS-90338）。 */
    DETECTED_PRIVATE_API_SYMBOLS("detectedPrivateApiSymbols", EvidenceKind.STRINGS),
    /** 包内检出的模板残留/重复应用特征列表（Apple 4.3 / Play Spam）。 */
    TEMPLATE_SPAM_INDICATORS("templateSpamIndicators", EvidenceKind.STRINGS),
    /** Apple 4.7：应用内是否嵌入 HTML5 小程序/小游戏或动态执行代码。 */
    HAS_MINI_APPS_OR_DYNAMIC_CODE("hasMiniAppsOrDynamicCode", EvidenceKind.FLAG),
    /** Apple 4.7：是否已完成内嵌小程序的年龄分级与原生 API 隔离。 */
    HAS_MINI_APP_COMPLIANCE_READY("hasMiniAppComplianceReady", EvidenceKind.FLAG),
    /** Apple Age Assurance：是否含约会/AI 伴侣/位置共享等 18+ 年龄验证内容。 */
    HAS_AGE_RESTRICTED_CONTENT("hasAgeRestrictedContent", EvidenceKind.FLAG),
    /** Apple Age Assurance：是否已接入 DeclaredAgeRange / 区域年龄验证。 */
    HAS_AGE_ASSURANCE_READY("hasAgeAssuranceReady", EvidenceKind.FLAG),
    /** Google Play ASI 安全扫描检出的高危漏洞列表（WebView SSL/Zip Slip/AES-ECB 等）。 */
    ASI_SECURITY_FINDINGS("asiSecurityFindings", EvidenceKind.STRINGS),
    /** Google Play 基础模块压缩下载量（字节）。 */
    BASE_MODULE_DOWNLOAD_BYTES("baseModuleDownloadBytes", EvidenceKind.SIZE),
    /** 本地安装包文件大小，不能用作基础模块下载量。 */
    PACKAGE_SIZE_BYTES("packageSizeBytes", EvidenceKind.SIZE),
    /** 欧盟 AI Act：面向欧盟的 AI 应用是否已履行 AI 交互告知与合成内容标识义务。 */
    HAS_EU_AI_ACT_COMPLIANCE("hasEuAiActCompliance", EvidenceKind.FLAG),
    /** 英国 UK AADC：面向英国可能涉及未成年人使用时是否已开启默认高隐私保护。 */
    HAS_UK_AADC_COMPLIANCE("hasUkAadcCompliance", EvidenceKind.FLAG),
    /** 美国华盛顿州 MHMDA：健康/健身类应用是否已提供独立健康隐私政策与明示同意。 */
    HAS_WA_MHMDA_COMPLIANCE("hasWaMhmdaCompliance", EvidenceKind.FLAG),
    /** 巴西 LGPD 隐私合规独立确认状态。 */
    HAS_BR_LGPD_COMPLIANCE("hasBrLgpdCompliance", EvidenceKind.FLAG),
    /** 日本 APPI 隐私合规独立确认状态。 */
    HAS_JP_APPI_COMPLIANCE("hasJpAppiCompliance", EvidenceKind.FLAG),
    /** 东南亚（新加坡/泰国）PDPA 隐私合规独立确认状态。 */
    HAS_SEA_PDPA_COMPLIANCE("hasSeaPdpaCompliance", EvidenceKind.FLAG),
    /** 韩国 PIPA 隐私合规独立确认状态。 */
    HAS_KR_PIPA_COMPLIANCE("hasKrPipaCompliance", EvidenceKind.FLAG),
    /** 印度 DPDP Act 隐私合规独立确认状态。 */
    HAS_IN_DPDP_COMPLIANCE("hasInDpdpCompliance", EvidenceKind.FLAG),
    /** 沙特 PDPL 隐私与跨境传输合规独立确认状态。 */
    HAS_SA_PDPL_COMPLIANCE("hasSaPdplCompliance", EvidenceKind.FLAG),
    /** X Developer Policy：是否已确认不将 X API 数据用于 AI 训练且遵守展示与同步删帖规范。 */
    HAS_XDEVELOPER_POLICY_COMPLIANCE("hasXDeveloperPolicyCompliance", EvidenceKind.FLAG),
    /** 客户端 IPA/APK/AAB 解析检出的结构化二进制与清单风险标记列表（格式：FLAG_CODE 或 FLAG_CODE:detail）。 */
    BINARY_HYGIENE_FLAGS("binaryHygieneFlags", EvidenceKind.STRINGS),
    /** 加拿大 PIPEDA / 魁北克 Law 25 隐私合规确认状态。 */
    HAS_CA_PIPEDA_COMPLIANCE("hasCaPipedaCompliance", EvidenceKind.FLAG),
    /** 澳大利亚 Privacy Act / APP 隐私合规确认状态。 */
    HAS_AU_PRIVACY_ACT_COMPLIANCE("hasAuPrivacyActCompliance", EvidenceKind.FLAG),
    /** 阿联酋（UAE）联邦 PDPL 隐私合规确认状态。 */
    HAS_AE_PDPL_COMPLIANCE("hasAePdplCompliance", EvidenceKind.FLAG),
    /** 瑞士 revFADP 隐私合规确认状态。 */
    HAS_CH_FADP_COMPLIANCE("hasChFadpCompliance", EvidenceKind.FLAG),
    /** 美国多州 Global Privacy Control (GPC) 退出追踪信号支持确认状态。 */
    HAS_US_GPC_SIGNAL_SUPPORT("hasUsGpcSignalSupport", EvidenceKind.FLAG),
    /** 英国 Online Safety Act（UGC/社交未成年人保护与非法内容治理）确认状态。 */
    HAS_UK_ONLINE_SAFETY_COMPLIANCE("hasUkOnlineSafetyCompliance", EvidenceKind.FLAG),
    /** 欧盟 EU Data Act 数据可携带与切换合规确认状态。 */
    HAS_EU_DATA_ACT_COMPLIANCE("hasEuDataActCompliance", EvidenceKind.FLAG),
    /** Google Play 2025 CSAE（儿童性虐待与剥削防制标准）确认状态。 */
    HAS_PLAY_CSAE_COMPLIANCE("hasPlayCsaeCompliance", EvidenceKind.FLAG),
    /** Apple 1.3 Kids 分类外链与商业行为家长门控（Parental Gate）确认状态。 */
    HAS_PARENTAL_GATE_VERIFIED("hasParentalGateVerified", EvidenceKind.FLAG),
    /** Apple 3.1.1 / Play 抽卡/盲盒概率公示确认状态。 */
    HAS_LOOT_BOX_ODDS_DISCLOSED("hasLootBoxOddsDisclosed", EvidenceKind.FLAG),
    /** 订阅周期、免费试用转正价格与便捷退订说明透明化确认状态。 */
    HAS_SUBSCRIPTION_CANCEL_TRANSPARENCY("hasSubscriptionCancelTransparency", EvidenceKind.FLAG),
    /** 后台定位耗电提示与系统可见状态指示器确认状态。 */
    HAS_BACKGROUND_LOCATION_DISCLAIMER("hasBackgroundLocationDisclaimer", EvidenceKind.FLAG),
    /** Google Play Data Safety 表单与包内第三方 SDK 一致性确认状态。 */
    HAS_PLAY_DATA_SAFETY_SYNCED("hasPlayDataSafetySynced", EvidenceKind.FLAG),
    /** App Store Privacy Nutrition Label 与 PrivacyInfo.xcprivacy 一致性确认状态。 */
    HAS_APPLE_NUTRITION_LABEL_SYNCED("hasAppleNutritionLabelSynced", EvidenceKind.FLAG),
    /** 付费/变现应用退款政策与账单支持入口确认状态。 */
    HAS_REFUND_POLICY_URL_READY("hasRefundPolicyUrlReady", EvidenceKind.FLAG),
    /** 广告体验合规（无冷启动突发插屏、激励视频明示奖励）确认状态。 */
    HAS_AD_EXPERIENCE_POLICY_VERIFIED("hasAdExperiencePolicyVerified", EvidenceKind.FLAG),
    /** Google Play Families 混合受众中立年龄筛选界面确认状态。 */
    HAS_PLAY_FAMILIES_AGE_SCREEN("hasPlayFamiliesAgeScreen", EvidenceKind.FLAG),
    /** 加密货币交易所牌照与禁止端侧挖矿合规确认状态。 */
    HAS_CRYPTO_LICENSE_VERIFIED("hasCryptoLicenseVerified", EvidenceKind.FLAG),
    /** 金融/借贷应用最高 APR 与还款周期（>=60 天）披露确认状态。 */
    HAS_FINANCIAL_APR_DISCLOSED("hasFinancialAprDisclosed", EvidenceKind.FLAG),
    /** 健康/医疗应用非医疗器械免责声明与监管认证确认状态。 */
    HAS_MEDICAL_DISCLAIMER_READY("hasMedicalDisclaimerReady", EvidenceKind.FLAG),
    /** 支持账号体系的应用是否已提供网页端（Web URL）账号删除入口。 */
    HAS_ACCOUNT_DELETION_WEB_URL("hasAccountDeletionWebUrl", EvidenceKind.FLAG),
    /** 开发者主体/公司名称（选填，用于 DDA 11.4 隐私政策正文一致性校验）。 */
    DEVELOPER_ENTITY_NAME("developerEntityName", EvidenceKind.TEXT),
    /** 开发者公开联系邮箱（选填，用于 DDA 11.4 隐私政策正文一致性校验）。 */
    DEVELOPER_CONTACT_EMAIL("developerContactEmail", EvidenceKind.TEXT),
    /** 广告投放落地页 URL（选填，用于探测跳转链路、Cloaking 风险与必备条款）。 */
    AD_LANDING_PAGE_URL("adLandingPageUrl", EvidenceKind.TEXT),
    /** 广告投放文案文本（选填，用于检测绝对化承诺与个人特征攻击等违禁词）。 */
    AD_COPY_TEXT("adCopyText", EvidenceKind.TEXT),
    /** App Store 必填技术支持页面 URL（Guideline 1.5 在线可达性探测）。 */
    SUPPORT_URL("supportUrl", EvidenceKind.TEXT),
    /** Apple 2.1(b)：是否已核实本次内购或订阅的提交要求和审核状态。 */
    HAS_IAP_PRODUCTS_SUBMITTED_VERIFIED("hasIapProductsSubmittedVerified", EvidenceKind.FLAG),
    /** Apple 4.5.4：是否将开启推送通知作为使用 App 的强制前提条件。 */
    REQUIRES_PUSH_NOTIFICATION_TO_USE("requiresPushNotificationToUse", EvidenceKind.FLAG),
    /** Apple 5.1.1(ii)：用户拒绝非必要系统权限后是否强制阻断或无“暂不”按钮。 */
    BLOCKS_APP_WHEN_PERMISSION_DENIED("blocksAppWhenPermissionDenied", EvidenceKind.FLAG),
    /** Apple 2.4.1：是否声明支持 iPad（含 Universal App）。 */
    DECLARES_IPAD_SUPPORT("declaresIpadSupport", EvidenceKind.FLAG),
    /** Apple 2.4.1：是否已完成 iPad 大屏布局与横竖屏适配核验。 */
    HAS_IPAD_LAYOUT_VERIFIED("hasIpadLayoutVerified", EvidenceKind.FLAG),
    /** Google Play 订阅：是否已正确接入 Account Hold / Pause / Grace Period 状态同步。 */
    HAS_PLAY_ACCOUNT_HOLD_VERIFIED("hasPlayAccountHoldVerified", EvidenceKind.FLAG),
    /** Apple 1.1.7 / Google Ratings & Deceptive Ads：是否存在诱导好评换奖励、拦截差评或欺骗性广告行为。 */
    HAS_INCENTIVIZED_REVIEW_OR_DECEPTIVE_ADS("hasIncentivizedReviewOrDeceptiveAds", EvidenceKind.FLAG),
    /** 服务端在线观测摘要。 */
    PRIVACY_PAGE("privacyPage", EvidenceKind.ONLINE),
    /** 服务端在线观测摘要。 */
    SUPPORT_PAGE("supportPage", EvidenceKind.ONLINE),
    /** 服务端在线观测摘要。 */
    LANDING_PAGE("landingPage", EvidenceKind.ONLINE),
    /** 服务端在线观测摘要。 */
    DEEP_LINK_FILE("deepLinkFile", EvidenceKind.ONLINE),
    /** 服务端在线观测摘要。 */
    ADS_FILE("adsFile", EvidenceKind.ONLINE),
    /** 服务端在线观测摘要。 */
    STORE_PRODUCTS("storeProducts", EvidenceKind.ONLINE),
    /** 服务端在线观测摘要。 */
    STORE_VITALS("storeVitals", EvidenceKind.ONLINE),
    /** 服务端在线观测摘要。 */
    STORE_METADATA("storeMetadata", EvidenceKind.ONLINE);

    private final String code;
    private final EvidenceKind kind;

    @JsonValue
    public String getCode() {
        return code;
    }

    /** 将规则中的动态字段解析为已注册的证据类型。 */
    public static EvidenceCode fromCode(String value) {
        for (EvidenceCode field : values()) {
            if (field.code.equals(value)) {
                return field;
            }
        }
        throw new IllegalArgumentException("未注册的证据字段");
    }
}
