package org.etd.compliance.engine.constant;

/**
 * 合规扫描发动机领域常量定义。
 */
public final class ComplianceEngineConstant {

    public static final String PLATFORM_IOS = "ios";
    public static final String PLATFORM_ANDROID = "android";
    public static final String PLATFORM_BOTH = "both";

    public static final String INPUT_MODE_BINARY = "binary";
    public static final String INPUT_MODE_CONFIG = "config";

    public static final String MARKET_GLOBAL = "GLOBAL";
    public static final String LOCALE_DEFAULT = "en";
    public static final String LOCALE_ZH = "zh";

    /** 唯一接受的采集协议，与采集器自身版本分别记录。 */
    public static final String EVIDENCE_PROTOCOL_VERSION = "1.1";

    /** 执行器和证据契约版本，行为变更时与发布视图一起升级。 */
    public static final String EXECUTOR_VERSION = "1.4.0";

    /** 只校验当前工作目录，不对应任何已发布版本。 */
    public static final String WORKING_VERSION = "WORKING";

    public static final String SEVERITY_BLOCKER = "BLOCKER";
    public static final String SEVERITY_WARNING = "WARNING";
    public static final String SEVERITY_INFO = "INFO";

    public static final String PILLAR_STORE_READINESS = "STORE_READINESS";
    public static final String PILLAR_PRIVACY_LAW = "PRIVACY_LAW";
    public static final String PILLAR_PAYMENT = "PAYMENT";
    public static final String PILLAR_AD_SAFETY = "AD_SAFETY";
    public static final String PILLAR_SECURITY_BINARY = "SECURITY_BINARY";

    public static final String CATEGORY_AD_NETWORK = "AD_NETWORK";
    public static final String CATEGORY_CMP = "CMP";
    public static final String CATEGORY_SOCIAL_LOGIN = "SOCIAL_LOGIN";
    public static final String CATEGORY_THIRD_PARTY_PAYMENT = "THIRD_PARTY_PAYMENT";
    public static final String CATEGORY_AI_PROVIDER = "AI_PROVIDER";
    public static final String CATEGORY_PROHIBITED_PROXY_SDK = "PROHIBITED_PROXY_SDK";

    public static final String EVAL_SDK_CONFLICT = "SDK_CONFLICT";
    public static final String EVAL_MISSING_ENTITLEMENT = "MISSING_ENTITLEMENT";
    public static final String EVAL_MISSING_MANIFEST_KEY = "MISSING_MANIFEST_KEY";
    public static final String EVAL_MIN_TARGET_SDK = "MIN_TARGET_SDK";
    public static final String EVAL_MIN_SDK_VERSION = "MIN_SDK_VERSION";
    public static final String EVAL_BOOLEAN_CONFIG_CONFLICT = "BOOLEAN_CONFIG_CONFLICT";
    public static final String EVAL_APP_ADS_TXT_CROSS_CHECK = "APP_ADS_TXT_CROSS_CHECK";
    public static final String EVAL_MISSING_SKADNETWORK = "MISSING_SKADNETWORK";
    public static final String EVAL_FORBIDDEN_PERMISSION = "FORBIDDEN_PERMISSION";
    public static final String EVAL_NATIVE_LIB_CHECK = "NATIVE_LIB_CHECK";
    public static final String EVAL_AD_ID_POLICY_CHECK = "AD_ID_POLICY_CHECK";
    public static final String EVAL_PLIST_DESCRIPTION_QUALITY = "PLIST_DESCRIPTION_QUALITY";
    public static final String EVAL_SCHEME_CHECK = "SCHEME_CHECK";
    public static final String EVAL_MIN_IOS_SDK = "MIN_IOS_SDK";
    public static final String EVAL_REQUIRED_REASON_API_CHECK = "REQUIRED_REASON_API_CHECK";
    public static final String EVAL_PRIVACY_POLICY_PROBE = "PRIVACY_POLICY_PROBE";
    public static final String EVAL_SECRET_LEAK_CHECK = "SECRET_LEAK_CHECK";
    public static final String EVAL_EXPORTED_COMPONENT_CHECK = "EXPORTED_COMPONENT_CHECK";
    public static final String EVAL_DEBUG_SIGN_DEV_ENDPOINT = "DEBUG_SIGN_DEV_ENDPOINT";
    public static final String EVAL_ELF_16KB_CHECK = "ELF_16KB_CHECK";
    public static final String EVAL_DEEP_LINK_PROBE = "DEEP_LINK_PROBE";
    public static final String EVAL_METADATA_TERMS_CHECK = "METADATA_TERMS_CHECK";
    public static final String EVAL_VERTICAL_COMPLIANCE_CHECK = "VERTICAL_COMPLIANCE_CHECK";
    public static final String EVAL_DEEPLINK_SCHEME_AUDIT = "DEEPLINK_SCHEME_AUDIT";
    public static final String EVAL_FAMILIES_ADS_WHITELIST = "FAMILIES_ADS_WHITELIST";
    public static final String EVAL_AD_TEST_MODE_CHECK = "AD_TEST_MODE_CHECK";
    public static final String EVAL_REGIONAL_EXTERNAL_PAYMENT = "REGIONAL_EXTERNAL_PAYMENT";
    public static final String EVAL_PRIVACY_SANDBOX_ADATTRIBUTION = "PRIVACY_SANDBOX_ADATTRIBUTION";
    public static final String EVAL_IOS_SDK_SIGNATURE = "IOS_SDK_SIGNATURE";
    public static final String EVAL_IOS_LOCAL_NETWORK = "IOS_LOCAL_NETWORK";
    public static final String EVAL_ANDROID_FGS_MATCH = "ANDROID_FGS_MATCH";
    public static final String EVAL_ANDROID_SAFETYNET = "ANDROID_SAFETYNET";
    public static final String EVAL_ANDROID_EDGE_LARGE_SCREEN = "ANDROID_EDGE_LARGE_SCREEN";
    public static final String EVAL_MIN_IOS_OS_VERSION = "MIN_IOS_OS_VERSION";
    public static final String EVAL_PRIVACY_POLICY_SDK_CONSISTENCY = "PRIVACY_POLICY_SDK_CONSISTENCY";
    public static final String EVAL_PROMINENT_DISCLOSURE = "PROMINENT_DISCLOSURE";
    public static final String EVAL_PRIVATE_API_CHECK = "PRIVATE_API_CHECK";
    public static final String EVAL_TEMPLATE_SPAM_CHECK = "TEMPLATE_SPAM_CHECK";
    public static final String EVAL_PUSH_NOTIFICATION_PERM = "PUSH_NOTIFICATION_PERM";
    public static final String EVAL_GOOGLE_ASI_VULNERABILITY = "GOOGLE_ASI_VULNERABILITY";
    public static final String EVAL_PLAY_ORG_ACCOUNT_REQUIRED = "PLAY_ORG_ACCOUNT_REQUIRED";
    public static final String EVAL_AAB_BASE_SIZE_LIMIT = "AAB_BASE_SIZE_LIMIT";
    public static final String EVAL_MISSING_PURPOSE_STRING = "MISSING_PURPOSE_STRING";
    public static final String EVAL_PCI_DSS_TRANSPORT = "PCI_DSS_TRANSPORT";
    public static final String EVAL_BINARY_HYGIENE_CHECK = "BINARY_HYGIENE_CHECK";
    public static final String EVAL_TRADEMARK_IMPERSONATION_CHECK = "TRADEMARK_IMPERSONATION_CHECK";
    public static final String EVAL_METADATA_PROMOTIONAL_CHECK = "METADATA_PROMOTIONAL_CHECK";
    public static final String EVAL_PRIVACY_ENTITY_CONSISTENCY = "PRIVACY_ENTITY_CONSISTENCY";
    public static final String EVAL_AD_LANDING_PAGE_PROBE = "AD_LANDING_PAGE_PROBE";
    public static final String EVAL_AD_COPY_POLICY_CHECK = "AD_COPY_POLICY_CHECK";
    public static final String EVAL_SUPPORT_URL_PROBE = "SUPPORT_URL_PROBE";
    public static final String EVAL_STORE_API_PROBE_CHECK = "STORE_API_PROBE_CHECK";

    public static final String STORE_API_APPLE_PUBLIC = "APPLE_PUBLIC_LOOKUP";
    public static final String STORE_API_APPLE_ASC = "APPLE_APP_STORE_CONNECT";
    public static final String STORE_API_GOOGLE_PLAY = "GOOGLE_PLAY_API";

    public static final String TRADEMARK_SCOPE_TITLE_ONLY = "TITLE_ONLY";
    public static final String TRADEMARK_SCOPE_ALL = "ALL";
    public static final String SOURCE_CODE_SIMPLE_ICONS = "simple_icons_catalog";
    public static final String SOURCE_CODE_WIKIDATA_OS_UI = "wikidata_os_ui_brands";

    public static final String CHECK_APPLE_IAP = "APPLE_UNSUBMITTED_IAP";
    public static final String CHECK_GOOGLE_VITALS = "GOOGLE_VITALS_THRESHOLD";

    public static final String GOODS_DIGITAL = "DIGITAL_GOODS";
    public static final String GOODS_PHYSICAL = "PHYSICAL_GOODS";

    private ComplianceEngineConstant() {
    }
}
