package org.etd.compliance.engine.constant;

/**
 * 合规扫描发动机领域常量定义。
 */
public final class ComplianceEngineConstant {

    public static final String PLATFORM_IOS = "ios";
    public static final String PLATFORM_ANDROID = "android";
    public static final String PLATFORM_BOTH = "both";

    public static final String MARKET_GLOBAL = "GLOBAL";
    public static final String LOCALE_DEFAULT = "en";
    public static final String LOCALE_ZH = "zh";

    public static final String RELEASE_STATUS_PUBLISHED = "PUBLISHED";

    public static final String SEVERITY_BLOCKER = "BLOCKER";
    public static final String SEVERITY_WARNING = "WARNING";
    public static final String SEVERITY_INFO = "INFO";

    public static final String PILLAR_STORE_READINESS = "STORE_READINESS";
    public static final String PILLAR_PRIVACY_LAW = "PRIVACY_LAW";
    public static final String PILLAR_PAYMENT = "PAYMENT";
    public static final String PILLAR_AD_SAFETY = "AD_SAFETY";

    public static final String CATEGORY_AD_NETWORK = "AD_NETWORK";
    public static final String CATEGORY_CMP = "CMP";
    public static final String CATEGORY_SOCIAL_LOGIN = "SOCIAL_LOGIN";
    public static final String CATEGORY_THIRD_PARTY_PAYMENT = "THIRD_PARTY_PAYMENT";

    public static final String EVAL_SDK_CONFLICT = "SDK_CONFLICT";
    public static final String EVAL_MISSING_ENTITLEMENT = "MISSING_ENTITLEMENT";
    public static final String EVAL_MISSING_MANIFEST_KEY = "MISSING_MANIFEST_KEY";
    public static final String EVAL_MIN_TARGET_SDK = "MIN_TARGET_SDK";
    public static final String EVAL_MIN_SDK_VERSION = "MIN_SDK_VERSION";
    public static final String EVAL_BOOLEAN_CONFIG_CONFLICT = "BOOLEAN_CONFIG_CONFLICT";
    public static final String EVAL_APP_ADS_TXT_CROSS_CHECK = "APP_ADS_TXT_CROSS_CHECK";
    public static final String EVAL_MISSING_SKADNETWORK = "MISSING_SKADNETWORK";

    public static final String GOODS_DIGITAL = "DIGITAL_GOODS";
    public static final String GOODS_PHYSICAL = "PHYSICAL_GOODS";

    private ComplianceEngineConstant() {
    }
}
