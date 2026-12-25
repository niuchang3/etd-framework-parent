package org.etd.compliance.engine.constant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 规则 JSON 的字段名及实际取值约束。仅作为开关声明的字段必须为 true，避免配置关闭后仍被执行。 */
@Getter
@RequiredArgsConstructor
public enum RuleConditionField {

    AD_ID_PERMISSION("adIdPermission", Kind.TEXT),
    ALLOW_SAFE_COMPATIBILITY_PHRASE("allowSafeCompatibilityPhrase", Kind.BOOLEAN),
    AUDIT_CUSTOM_SCHEMES_AND_AUTO_VERIFY("auditCustomSchemesAndAutoVerify", Kind.ENABLED),
    BUSINESS_GOODS_TYPE("businessGoodsType", Kind.TEXT),
    CERTIFIED_SDK_CODES("certifiedSdkCodes", Kind.SDK_LIST),
    CHECK_AD_ATTRIBUTION_AND_SANDBOX("checkAdAttributionAndSandbox", Kind.ENABLED),
    CHECK_DESCRIPTION("checkDescription", Kind.BOOLEAN),
    CHECK_DETECTED_SDK_REQUIRED_REASON_APIS("checkDetectedSdkRequiredReasonApis", Kind.ENABLED),
    CHECK_DETECTED_SDKS("checkDetectedSdks", Kind.ENABLED),
    CHECK_FIELD("checkField", Kind.TEXT),
    CHECK_PACKAGE_NAME("checkPackageName", Kind.BOOLEAN),
    CHECK_REGIONAL_EXTERNAL_PAYMENT("checkRegionalExternalPayment", Kind.ENABLED),
    CHECK_ROBOTS_TXT_BLOCK("checkRobotsTxtBlock", Kind.ENABLED),
    CHECK_SPECIAL_VERTICALS("checkSpecialVerticals", Kind.ENABLED),
    CHECK_TEMPLATE_INDICATORS("checkTemplateIndicators", Kind.ENABLED),
    CHECK_TITLE("checkTitle", Kind.BOOLEAN),
    CHECK_TYPE("checkType", Kind.TEXT),
    CHECK_UNPROTECTED_EXPORTED("checkUnprotectedExported", Kind.ENABLED),
    DETECT_ANY_ENTITLEMENT("detectAnyEntitlement", Kind.TEXT_LIST),
    EXPECTED_BOOLEAN("expectedBoolean", Kind.ENABLED),
    FLAG_CODE("flagCode", Kind.TEXT),
    FORBID_AD_TEST_MODE("forbidAdTestMode", Kind.ENABLED),
    FORBID_ASI_VULNERABILITIES("forbidAsiVulnerabilities", Kind.ENABLED),
    FORBID_CLIENT_SIDE_SECRETS("forbidClientSideSecrets", Kind.ENABLED),
    FORBID_CROSS_PLATFORM_NAMES("forbidCrossPlatformNames", Kind.ENABLED),
    FORBID_DEBUG_CERT_AND_DEV_URLS("forbidDebugCertAndDevUrls", Kind.ENABLED),
    FORBID_DEPRECATED_SAFETY_NET("forbidDeprecatedSafetyNet", Kind.ENABLED),
    FORBID_PERSONAL_ACCOUNT_FOR_SENSITIVE_VERTICALS("forbidPersonalAccountForSensitiveVerticals", Kind.ENABLED),
    FORBID_PRIVATE_API_SYMBOLS("forbidPrivateApiSymbols", Kind.ENABLED),
    FORBIDDEN_AD_COPY_TERMS("forbiddenAdCopyTerms", Kind.TEXT_LIST),
    FORBIDDEN_AD_MOB_APP_ID_PREFIX("forbiddenAdMobAppIdPrefix", Kind.TEXT),
    FORBIDDEN_TERMS("forbiddenTerms", Kind.TEXT_LIST),
    FORBIDDEN_TITLE_TERMS("forbiddenTitleTerms", Kind.TEXT_LIST),
    FORBIDDEN_TRUE_CONFIG_KEY("forbiddenTrueConfigKey", Kind.FLAG),
    FORBIDDEN_TRUE_FLAG("forbiddenTrueFlag", Kind.FLAG),
    FORBIDDEN_WORDS("forbiddenWords", Kind.TEXT_LIST),
    HAS_ANY_SDK("hasAnySdk", Kind.SDK_LIST),
    HAS_SDK_CATEGORY("hasSdkCategory", Kind.CATEGORY),
    HAS_SDK_CODE("hasSdkCode", Kind.SDK),
    INCLUDE_KEYWORDS("includeKeywords", Kind.TEXT_LIST),
    MAX_ANR_RATE("maxAnrRate", Kind.RATE),
    MAX_BASE_SIZE_MB("maxBaseSizeMb", Kind.POSITIVE),
    MAX_CRASH_RATE("maxCrashRate", Kind.RATE),
    MAX_REDIRECTS("maxRedirects", Kind.NON_NEGATIVE),
    MIN_ELF_ALIGNMENT_BYTES("minElfAlignmentBytes", Kind.ALIGNMENT),
    MIN_IOS_SDK("minIosSdk", Kind.VERSION),
    MIN_LENGTH("minLength", Kind.POSITIVE),
    MIN_OS_VERSION("minOsVersion", Kind.VERSION),
    MIN_TARGET_SDK("minTargetSdk", Kind.POSITIVE),
    ONLY_FOR_GOODS_TYPE("onlyForGoodsType", Kind.TEXT),
    PERMISSIONS("permissions", Kind.TEXT_LIST),
    REQUIRE_ANY_SDK_CATEGORY("requireAnySdkCategory", Kind.CATEGORY),
    REQUIRE_ARM64_WHEN_NATIVE_LIBS_PRESENT("requireArm64WhenNativeLibsPresent", Kind.ENABLED),
    REQUIRE_CMP_FOR_CATEGORIES("requireCmpForCategories", Kind.CATEGORY_LIST),
    REQUIRE_CMP_FOR_SDKS("requireCmpForSdks", Kind.SDK_LIST),
    REQUIRE_CONSENT_MODE_V2_FOR_SDKS("requireConsentModeV2ForSdks", Kind.SDK_LIST),
    REQUIRE_FLAG_FALSE("requireFlagFalse", Kind.FLAG),
    REQUIRE_FRAMEWORK_CODE_SIGNATURE("requireFrameworkCodeSignature", Kind.ENABLED),
    REQUIRE_GRANULAR_FGS_PERMISSION_AND_SERVICE_TYPE("requireGranularFgsPermissionAndServiceType", Kind.ENABLED),
    REQUIRE_HTTPS("requireHttps", Kind.ENABLED),
    REQUIRE_INFO_PLIST_PURPOSE_STRINGS_FOR_LINKED_FRAMEWORKS("requireInfoPlistPurposeStringsForLinkedFrameworks", Kind.ENABLED),
    REQUIRE_LOCAL_NETWORK_USAGE_WHEN_BONJOUR_PRESENT("requireLocalNetworkUsageWhenBonjourPresent", Kind.ENABLED),
    REQUIRE_PLIST_KEY("requirePlistKey", Kind.TEXT),
    REQUIRE_POST_NOTIFICATIONS_FOR_PUSH_SDKS("requirePostNotificationsForPushSdks", Kind.ENABLED),
    REQUIRE_PROMINENT_DISCLOSURE_FOR_SENSITIVE_PERMS("requireProminentDisclosureForSensitivePerms", Kind.ENABLED),
    REQUIRE_QUESTIONNAIRE_TRUE("requireQuestionnaireTrue", Kind.FLAG),
    REQUIRE_REACHABLE("requireReachable", Kind.ENABLED),
    REQUIRE_SECURE_TRANSPORT_FOR_PAYMENT_SDKS("requireSecureTransportForPaymentSdks", Kind.ENABLED),
    REQUIRE_WELL_KNOWN_MATCH("requireWellKnownMatch", Kind.ENABLED),
    WHEN_IOS_FLAG_TRUE("whenIosFlagTrue", Kind.FLAG),
    REQUIRED_PLIST_KEYS("requiredPlistKeys", Kind.TEXT_LIST),
    SDK_CODE("sdkCode", Kind.SDK),
    SKIP_WHEN_BINARY_MODE("skipWhenBinaryMode", Kind.BOOLEAN),
    TARGET_CATEGORY("targetCategory", Kind.TEXT),
    UNLESS_FLAG_MARKETS("unlessFlagMarkets", Kind.TEXT_LIST),
    UNLESS_FLAG_TRUE("unlessFlagTrue", Kind.FLAG),
    UNLESS_HAS_ENTITLEMENT("unlessHasEntitlement", Kind.TEXT),
    UNLESS_HAS_ENTITLEMENTS("unlessHasEntitlements", Kind.TEXT_LIST),
    VERIFY_POLICY_MENTIONS_DETECTED_SDKS("verifyPolicyMentionsDetectedSdks", Kind.ENABLED),
    WARN16_KB_ALIGNMENT_WHEN_NATIVE_LIBS_PRESENT("warn16KbAlignmentWhenNativeLibsPresent", Kind.ENABLED),
    WARN_LOCKED_ORIENTATION_OR_NON_RESIZABLE("warnLockedOrientationOrNonResizable", Kind.ENABLED),
    WATCHED_VALUES("watchedValues", Kind.TEXT_LIST),
    WHEN_HAS_ANY_SDK_CATEGORY("whenHasAnySdkCategory", Kind.CATEGORY_LIST),
    WHEN_HAS_BACKGROUND_LOCATION("whenHasBackgroundLocation", Kind.ENABLED),
    WHEN_HAS_SDK_CATEGORY("whenHasSdkCategory", Kind.CATEGORY),
    WHEN_QUESTIONNAIRE_TRUE("whenQuestionnaireTrue", Kind.FLAG),
    WHEN_VERTICAL_CATEGORY("whenVerticalCategory", Kind.TEXT);

    /** condition_json 使用的协议键。 */
    private final String code;
    /** 检查原始 JSON 类型和业务引用，禁止隐式类型转换。 */
    private final Kind kind;

    /** 仅用于内部校验，不是接口状态码。 */
    public enum Kind {
        ENABLED, BOOLEAN, POSITIVE, NON_NEGATIVE, RATE, ALIGNMENT, VERSION, TEXT, TEXT_LIST,
        FLAG, SDK, SDK_LIST, CATEGORY, CATEGORY_LIST
    }
}
