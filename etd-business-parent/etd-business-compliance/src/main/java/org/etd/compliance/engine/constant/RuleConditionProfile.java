package org.etd.compliance.engine.constant;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.Getter;

/**
 * 每个配置分支声明评估器编码、可执行平台和完整字段集合。
 * 同一类型有多个分支时精确匹配，防止前一分支吞掉额外条件。
 */
@Getter
public enum RuleConditionProfile {

    AAB_BASE_SIZE_LIMIT(ComplianceEngineConstant.EVAL_AAB_BASE_SIZE_LIMIT,
            ComplianceEngineConstant.PLATFORM_ANDROID, RuleConditionField.MAX_BASE_SIZE_MB),
    AD_COPY_POLICY_CHECK(ComplianceEngineConstant.EVAL_AD_COPY_POLICY_CHECK,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.FORBIDDEN_AD_COPY_TERMS),
    AD_ID_POLICY_CHECK(ComplianceEngineConstant.EVAL_AD_ID_POLICY_CHECK,
            ComplianceEngineConstant.PLATFORM_ANDROID, RuleConditionField.AD_ID_PERMISSION),
    AD_LANDING_PAGE_PROBE(ComplianceEngineConstant.EVAL_AD_LANDING_PAGE_PROBE,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.MAX_REDIRECTS),
    AD_TEST_MODE_CHECK(ComplianceEngineConstant.EVAL_AD_TEST_MODE_CHECK,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.FORBID_AD_TEST_MODE),
    ANDROID_EDGE_LARGE_SCREEN(ComplianceEngineConstant.EVAL_ANDROID_EDGE_LARGE_SCREEN,
            ComplianceEngineConstant.PLATFORM_ANDROID, RuleConditionField.WARN_LOCKED_ORIENTATION_OR_NON_RESIZABLE),
    ANDROID_FGS_MATCH(ComplianceEngineConstant.EVAL_ANDROID_FGS_MATCH,
            ComplianceEngineConstant.PLATFORM_ANDROID,
            RuleConditionField.REQUIRE_GRANULAR_FGS_PERMISSION_AND_SERVICE_TYPE),
    ANDROID_SAFETYNET(ComplianceEngineConstant.EVAL_ANDROID_SAFETYNET,
            ComplianceEngineConstant.PLATFORM_ANDROID, RuleConditionField.FORBID_DEPRECATED_SAFETY_NET),
    APP_ADS_TXT_CROSS_CHECK(ComplianceEngineConstant.EVAL_APP_ADS_TXT_CROSS_CHECK,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.CHECK_ROBOTS_TXT_BLOCK,
            RuleConditionField.HAS_SDK_CATEGORY),
    BINARY_HYGIENE_CHECK_FLAG(ComplianceEngineConstant.EVAL_BINARY_HYGIENE_CHECK,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.FLAG_CODE),
    BINARY_HYGIENE_CHECK_SDK_FLAG(ComplianceEngineConstant.EVAL_BINARY_HYGIENE_CHECK,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.FLAG_CODE,
            RuleConditionField.WHEN_HAS_SDK_CATEGORY),
    BOOLEAN_CONFIG_CONFLICT_FORBIDDEN(ComplianceEngineConstant.EVAL_BOOLEAN_CONFIG_CONFLICT,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.FORBIDDEN_TRUE_FLAG),
    BOOLEAN_CONFIG_CONFLICT_EXEMPTION(ComplianceEngineConstant.EVAL_BOOLEAN_CONFIG_CONFLICT,
            ComplianceEngineConstant.PLATFORM_IOS, RuleConditionField.WHEN_QUESTIONNAIRE_TRUE,
            RuleConditionField.UNLESS_FLAG_TRUE, RuleConditionField.REQUIRE_QUESTIONNAIRE_TRUE),
    BOOLEAN_CONFIG_CONFLICT_WEB(ComplianceEngineConstant.EVAL_BOOLEAN_CONFIG_CONFLICT,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.WHEN_QUESTIONNAIRE_TRUE,
            RuleConditionField.WHEN_IOS_FLAG_TRUE, RuleConditionField.REQUIRE_QUESTIONNAIRE_TRUE),
    BOOLEAN_CONFIG_CONFLICT_TRIGGERED(ComplianceEngineConstant.EVAL_BOOLEAN_CONFIG_CONFLICT,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.REQUIRE_QUESTIONNAIRE_TRUE,
            RuleConditionField.WHEN_QUESTIONNAIRE_TRUE),
    BOOLEAN_CONFIG_CONFLICT_REQUIRED(ComplianceEngineConstant.EVAL_BOOLEAN_CONFIG_CONFLICT,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.REQUIRE_QUESTIONNAIRE_TRUE),
    BOOLEAN_CONFIG_CONFLICT_SDK_SETTING(ComplianceEngineConstant.EVAL_BOOLEAN_CONFIG_CONFLICT,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.FORBIDDEN_TRUE_CONFIG_KEY,
            RuleConditionField.HAS_SDK_CODE),
    BOOLEAN_CONFIG_CONFLICT_APP_ID(ComplianceEngineConstant.EVAL_BOOLEAN_CONFIG_CONFLICT,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.FORBIDDEN_AD_MOB_APP_ID_PREFIX),
    BOOLEAN_CONFIG_CONFLICT_VERTICAL(ComplianceEngineConstant.EVAL_BOOLEAN_CONFIG_CONFLICT,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.REQUIRE_QUESTIONNAIRE_TRUE,
            RuleConditionField.WHEN_VERTICAL_CATEGORY),
    BOOLEAN_CONFIG_CONFLICT_CATEGORIES(ComplianceEngineConstant.EVAL_BOOLEAN_CONFIG_CONFLICT,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.REQUIRE_QUESTIONNAIRE_TRUE,
            RuleConditionField.WHEN_HAS_ANY_SDK_CATEGORY),
    BOOLEAN_CONFIG_CONFLICT_LOCATION(ComplianceEngineConstant.EVAL_BOOLEAN_CONFIG_CONFLICT,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.REQUIRE_QUESTIONNAIRE_TRUE,
            RuleConditionField.WHEN_HAS_BACKGROUND_LOCATION),
    DEBUG_SIGN_DEV_ENDPOINT(ComplianceEngineConstant.EVAL_DEBUG_SIGN_DEV_ENDPOINT,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.FORBID_DEBUG_CERT_AND_DEV_URLS),
    DEEP_LINK_PROBE(ComplianceEngineConstant.EVAL_DEEP_LINK_PROBE,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.REQUIRE_WELL_KNOWN_MATCH),
    DEEPLINK_SCHEME_AUDIT(ComplianceEngineConstant.EVAL_DEEPLINK_SCHEME_AUDIT,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.AUDIT_CUSTOM_SCHEMES_AND_AUTO_VERIFY),
    ELF_16KB_CHECK(ComplianceEngineConstant.EVAL_ELF_16KB_CHECK,
            ComplianceEngineConstant.PLATFORM_ANDROID, RuleConditionField.MIN_ELF_ALIGNMENT_BYTES),
    EXPORTED_COMPONENT_CHECK(ComplianceEngineConstant.EVAL_EXPORTED_COMPONENT_CHECK,
            ComplianceEngineConstant.PLATFORM_ANDROID, RuleConditionField.CHECK_UNPROTECTED_EXPORTED),
    FAMILIES_ADS_WHITELIST(ComplianceEngineConstant.EVAL_FAMILIES_ADS_WHITELIST,
            ComplianceEngineConstant.PLATFORM_ANDROID, RuleConditionField.CERTIFIED_SDK_CODES),
    FORBIDDEN_PERMISSION(ComplianceEngineConstant.EVAL_FORBIDDEN_PERMISSION,
            ComplianceEngineConstant.PLATFORM_ANDROID, RuleConditionField.PERMISSIONS),
    GOOGLE_ASI_VULNERABILITY_FORBID_ASI_VULNERABILITIES(ComplianceEngineConstant.EVAL_GOOGLE_ASI_VULNERABILITY,
            ComplianceEngineConstant.PLATFORM_ANDROID, RuleConditionField.FORBID_ASI_VULNERABILITIES),
    GOOGLE_ASI_VULNERABILITY_INCLUDE_KEYWORDS(ComplianceEngineConstant.EVAL_GOOGLE_ASI_VULNERABILITY,
            ComplianceEngineConstant.PLATFORM_ANDROID, RuleConditionField.INCLUDE_KEYWORDS),
    IOS_LOCAL_NETWORK(ComplianceEngineConstant.EVAL_IOS_LOCAL_NETWORK,
            ComplianceEngineConstant.PLATFORM_IOS,
            RuleConditionField.REQUIRE_LOCAL_NETWORK_USAGE_WHEN_BONJOUR_PRESENT),
    IOS_SDK_SIGNATURE(ComplianceEngineConstant.EVAL_IOS_SDK_SIGNATURE,
            ComplianceEngineConstant.PLATFORM_IOS, RuleConditionField.REQUIRE_FRAMEWORK_CODE_SIGNATURE),
    METADATA_PROMOTIONAL_CHECK(ComplianceEngineConstant.EVAL_METADATA_PROMOTIONAL_CHECK,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.FORBIDDEN_TITLE_TERMS),
    METADATA_TERMS_CHECK_FORBID_CROSS_PLATFORM_NAMES(ComplianceEngineConstant.EVAL_METADATA_TERMS_CHECK,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.FORBID_CROSS_PLATFORM_NAMES),
    METADATA_TERMS_CHECK_FORBIDDEN_TERMS(ComplianceEngineConstant.EVAL_METADATA_TERMS_CHECK,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.FORBIDDEN_TERMS),
    MIN_IOS_OS_VERSION(ComplianceEngineConstant.EVAL_MIN_IOS_OS_VERSION,
            ComplianceEngineConstant.PLATFORM_IOS, RuleConditionField.MIN_OS_VERSION),
    MIN_IOS_SDK(ComplianceEngineConstant.EVAL_MIN_IOS_SDK,
            ComplianceEngineConstant.PLATFORM_IOS, RuleConditionField.MIN_IOS_SDK),
    MIN_SDK_VERSION_CHECK_DETECTED_SDKS(ComplianceEngineConstant.EVAL_MIN_SDK_VERSION,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.CHECK_DETECTED_SDKS),
    MIN_SDK_VERSION_SDK_CODE(ComplianceEngineConstant.EVAL_MIN_SDK_VERSION,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.SDK_CODE),
    MIN_TARGET_SDK(ComplianceEngineConstant.EVAL_MIN_TARGET_SDK,
            ComplianceEngineConstant.PLATFORM_ANDROID, RuleConditionField.MIN_TARGET_SDK),
    MISSING_ENTITLEMENT_DETECT_ANY_ENTITLEMENT(ComplianceEngineConstant.EVAL_MISSING_ENTITLEMENT,
            ComplianceEngineConstant.PLATFORM_IOS, RuleConditionField.DETECT_ANY_ENTITLEMENT),
    MISSING_MANIFEST_KEY_PRIVACY(ComplianceEngineConstant.EVAL_MISSING_MANIFEST_KEY,
            ComplianceEngineConstant.PLATFORM_IOS, RuleConditionField.CHECK_FIELD,
            RuleConditionField.EXPECTED_BOOLEAN),
    MISSING_MANIFEST_KEY_PLIST(ComplianceEngineConstant.EVAL_MISSING_MANIFEST_KEY,
            ComplianceEngineConstant.PLATFORM_IOS, RuleConditionField.REQUIRED_PLIST_KEYS),
    MISSING_MANIFEST_KEY_CONSENT(ComplianceEngineConstant.EVAL_MISSING_MANIFEST_KEY,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.REQUIRE_ANY_SDK_CATEGORY,
            RuleConditionField.REQUIRE_CMP_FOR_CATEGORIES, RuleConditionField.REQUIRE_CMP_FOR_SDKS,
            RuleConditionField.REQUIRE_CONSENT_MODE_V2_FOR_SDKS),
    MISSING_MANIFEST_KEY_CMP_CATEGORIES(ComplianceEngineConstant.EVAL_MISSING_MANIFEST_KEY,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.REQUIRE_CMP_FOR_CATEGORIES),
    MISSING_MANIFEST_KEY_CMP_SDK(ComplianceEngineConstant.EVAL_MISSING_MANIFEST_KEY,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.REQUIRE_CMP_FOR_SDKS),
    MISSING_MANIFEST_KEY_CONSENT_V2(ComplianceEngineConstant.EVAL_MISSING_MANIFEST_KEY,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.REQUIRE_CONSENT_MODE_V2_FOR_SDKS),
    MISSING_PURPOSE_STRING(ComplianceEngineConstant.EVAL_MISSING_PURPOSE_STRING,
            ComplianceEngineConstant.PLATFORM_IOS,
            RuleConditionField.REQUIRE_INFO_PLIST_PURPOSE_STRINGS_FOR_LINKED_FRAMEWORKS),
    MISSING_SKADNETWORK(ComplianceEngineConstant.EVAL_MISSING_SKADNETWORK,
            ComplianceEngineConstant.PLATFORM_IOS, RuleConditionField.HAS_SDK_CATEGORY,
            RuleConditionField.REQUIRE_PLIST_KEY),
    NATIVE_LIB_CHECK_REQUIRE_ARM64_WHEN_NATIVE_LIBS_PRESENT(ComplianceEngineConstant.EVAL_NATIVE_LIB_CHECK,
            ComplianceEngineConstant.PLATFORM_ANDROID, RuleConditionField.REQUIRE_ARM64_WHEN_NATIVE_LIBS_PRESENT),
    NATIVE_LIB_CHECK_SKIP_WHEN_BINARY_MODE(ComplianceEngineConstant.EVAL_NATIVE_LIB_CHECK,
            ComplianceEngineConstant.PLATFORM_ANDROID, RuleConditionField.SKIP_WHEN_BINARY_MODE,
            RuleConditionField.WARN16_KB_ALIGNMENT_WHEN_NATIVE_LIBS_PRESENT),
    PCI_DSS_TRANSPORT(ComplianceEngineConstant.EVAL_PCI_DSS_TRANSPORT,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.REQUIRE_SECURE_TRANSPORT_FOR_PAYMENT_SDKS),
    PLAY_ORG_ACCOUNT_REQUIRED(ComplianceEngineConstant.EVAL_PLAY_ORG_ACCOUNT_REQUIRED,
            ComplianceEngineConstant.PLATFORM_ANDROID,
            RuleConditionField.FORBID_PERSONAL_ACCOUNT_FOR_SENSITIVE_VERTICALS),
    PLIST_DESCRIPTION_QUALITY(ComplianceEngineConstant.EVAL_PLIST_DESCRIPTION_QUALITY,
            ComplianceEngineConstant.PLATFORM_IOS, RuleConditionField.FORBIDDEN_WORDS,
            RuleConditionField.MIN_LENGTH),
    PRIVACY_ENTITY_CONSISTENCY(ComplianceEngineConstant.EVAL_PRIVACY_ENTITY_CONSISTENCY,
            ComplianceEngineConstant.PLATFORM_BOTH),
    PRIVACY_POLICY_PROBE(ComplianceEngineConstant.EVAL_PRIVACY_POLICY_PROBE,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.REQUIRE_HTTPS,
            RuleConditionField.REQUIRE_REACHABLE),
    PRIVACY_POLICY_SDK_CONSISTENCY(ComplianceEngineConstant.EVAL_PRIVACY_POLICY_SDK_CONSISTENCY,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.VERIFY_POLICY_MENTIONS_DETECTED_SDKS),
    PRIVACY_SANDBOX_ADATTRIBUTION(ComplianceEngineConstant.EVAL_PRIVACY_SANDBOX_ADATTRIBUTION,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.CHECK_AD_ATTRIBUTION_AND_SANDBOX),
    PRIVATE_API_CHECK(ComplianceEngineConstant.EVAL_PRIVATE_API_CHECK,
            ComplianceEngineConstant.PLATFORM_IOS, RuleConditionField.FORBID_PRIVATE_API_SYMBOLS),
    PROMINENT_DISCLOSURE(ComplianceEngineConstant.EVAL_PROMINENT_DISCLOSURE,
            ComplianceEngineConstant.PLATFORM_ANDROID,
            RuleConditionField.REQUIRE_PROMINENT_DISCLOSURE_FOR_SENSITIVE_PERMS),
    PUSH_NOTIFICATION_PERM(ComplianceEngineConstant.EVAL_PUSH_NOTIFICATION_PERM,
            ComplianceEngineConstant.PLATFORM_ANDROID, RuleConditionField.REQUIRE_POST_NOTIFICATIONS_FOR_PUSH_SDKS),
    REGIONAL_EXTERNAL_PAYMENT(ComplianceEngineConstant.EVAL_REGIONAL_EXTERNAL_PAYMENT,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.CHECK_REGIONAL_EXTERNAL_PAYMENT),
    REQUIRED_REASON_API_CHECK_DETECTED(ComplianceEngineConstant.EVAL_REQUIRED_REASON_API_CHECK,
            ComplianceEngineConstant.PLATFORM_IOS, RuleConditionField.CHECK_DETECTED_SDK_REQUIRED_REASON_APIS),
    REQUIRED_REASON_API_CHECK_TARGET_CATEGORY(ComplianceEngineConstant.EVAL_REQUIRED_REASON_API_CHECK,
            ComplianceEngineConstant.PLATFORM_IOS, RuleConditionField.TARGET_CATEGORY),
    SCHEME_CHECK_VALUES(ComplianceEngineConstant.EVAL_SCHEME_CHECK,
            ComplianceEngineConstant.PLATFORM_IOS, RuleConditionField.CHECK_FIELD,
            RuleConditionField.WATCHED_VALUES),
    SCHEME_CHECK_GOODS(ComplianceEngineConstant.EVAL_SCHEME_CHECK,
            ComplianceEngineConstant.PLATFORM_IOS, RuleConditionField.CHECK_FIELD,
            RuleConditionField.ONLY_FOR_GOODS_TYPE, RuleConditionField.WATCHED_VALUES),
    SDK_CONFLICT_SDK_LIST(ComplianceEngineConstant.EVAL_SDK_CONFLICT,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.HAS_ANY_SDK,
            RuleConditionField.REQUIRE_FLAG_FALSE),
    SDK_CONFLICT_ENTITLEMENTS(ComplianceEngineConstant.EVAL_SDK_CONFLICT,
            ComplianceEngineConstant.PLATFORM_IOS, RuleConditionField.BUSINESS_GOODS_TYPE,
            RuleConditionField.HAS_SDK_CATEGORY, RuleConditionField.UNLESS_HAS_ENTITLEMENTS),
    SDK_CONFLICT_REGIONAL(ComplianceEngineConstant.EVAL_SDK_CONFLICT,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.BUSINESS_GOODS_TYPE,
            RuleConditionField.HAS_SDK_CATEGORY, RuleConditionField.UNLESS_FLAG_MARKETS,
            RuleConditionField.UNLESS_FLAG_TRUE),
    SDK_CONFLICT_SDK_TRIGGER(ComplianceEngineConstant.EVAL_SDK_CONFLICT,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.HAS_SDK_CODE,
            RuleConditionField.WHEN_QUESTIONNAIRE_TRUE),
    SDK_CONFLICT_CATEGORY_FLAG(ComplianceEngineConstant.EVAL_SDK_CONFLICT,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.HAS_SDK_CATEGORY,
            RuleConditionField.REQUIRE_FLAG_FALSE),
    SDK_CONFLICT_CATEGORY(ComplianceEngineConstant.EVAL_SDK_CONFLICT,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.HAS_SDK_CATEGORY),
    SDK_CONFLICT_ENTITLEMENT(ComplianceEngineConstant.EVAL_SDK_CONFLICT,
            ComplianceEngineConstant.PLATFORM_IOS, RuleConditionField.BUSINESS_GOODS_TYPE,
            RuleConditionField.HAS_SDK_CATEGORY, RuleConditionField.UNLESS_HAS_ENTITLEMENT),
    SDK_CONFLICT_FLAG_EXEMPTION(ComplianceEngineConstant.EVAL_SDK_CONFLICT,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.HAS_SDK_CATEGORY,
            RuleConditionField.UNLESS_FLAG_TRUE),
    SDK_CONFLICT_GOODS(ComplianceEngineConstant.EVAL_SDK_CONFLICT,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.BUSINESS_GOODS_TYPE,
            RuleConditionField.HAS_SDK_CATEGORY),
    SECRET_LEAK_CHECK_FORBID_CLIENT_SIDE_SECRETS(ComplianceEngineConstant.EVAL_SECRET_LEAK_CHECK,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.FORBID_CLIENT_SIDE_SECRETS),
    SECRET_LEAK_CHECK_INCLUDE_KEYWORDS(ComplianceEngineConstant.EVAL_SECRET_LEAK_CHECK,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.INCLUDE_KEYWORDS),
    STORE_API_PROBE_CHECK_APPLE(ComplianceEngineConstant.EVAL_STORE_API_PROBE_CHECK,
            ComplianceEngineConstant.PLATFORM_IOS, RuleConditionField.CHECK_TYPE, RuleConditionField.WHEN_QUESTIONNAIRE_TRUE),
    STORE_API_PROBE_CHECK_GOOGLE(ComplianceEngineConstant.EVAL_STORE_API_PROBE_CHECK,
            ComplianceEngineConstant.PLATFORM_ANDROID, RuleConditionField.CHECK_TYPE,
            RuleConditionField.MAX_ANR_RATE, RuleConditionField.MAX_CRASH_RATE),
    SUPPORT_URL_PROBE(ComplianceEngineConstant.EVAL_SUPPORT_URL_PROBE,
            ComplianceEngineConstant.PLATFORM_BOTH),
    TEMPLATE_SPAM_CHECK(ComplianceEngineConstant.EVAL_TEMPLATE_SPAM_CHECK,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.CHECK_TEMPLATE_INDICATORS),
    TRADEMARK_IMPERSONATION_CHECK(ComplianceEngineConstant.EVAL_TRADEMARK_IMPERSONATION_CHECK,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.ALLOW_SAFE_COMPATIBILITY_PHRASE,
            RuleConditionField.CHECK_DESCRIPTION, RuleConditionField.CHECK_PACKAGE_NAME,
            RuleConditionField.CHECK_TITLE),
    VERTICAL_COMPLIANCE_CHECK(ComplianceEngineConstant.EVAL_VERTICAL_COMPLIANCE_CHECK,
            ComplianceEngineConstant.PLATFORM_BOTH, RuleConditionField.CHECK_SPECIAL_VERTICALS);

    /** 关联实际注册的评估器。 */
    private final String type;
    /** both 表示允许按平台缩小范围。 */
    private final String platform;
    /** 该分支要求的字段和类型。 */
    private final List<RuleConditionField> fields;
    /** 用于按集合匹配，不依赖 JSON 键顺序。 */
    private final Set<String> keys;

    RuleConditionProfile(String type, String platform, RuleConditionField... fields) {
        this.type = type;
        this.platform = platform;
        this.fields = List.of(fields);
        Set<String> names = new HashSet<>();
        for (RuleConditionField field : fields) {
            names.add(field.getCode());
        }
        keys = Set.copyOf(names);
    }

    /** @return 该执行分支能提供给中英文报告模板的参数名 */
    public Set<String> getTemplateParameters() {
        return switch (this) {
            case AAB_BASE_SIZE_LIMIT -> Set.of("currentSizeMb", "maxSizeMb");
            case AD_COPY_POLICY_CHECK -> Set.of("matchedAdCopyTerms");
            case AD_LANDING_PAGE_PROBE -> Set.of("landingPageIssues");
            case AD_TEST_MODE_CHECK -> Set.of("adTestIndicators");
            case ANDROID_EDGE_LARGE_SCREEN, ANDROID_SAFETYNET, PRIVACY_SANDBOX_ADATTRIBUTION, PUSH_NOTIFICATION_PERM -> Set.of("detail");
            case ANDROID_FGS_MATCH -> Set.of("fgsIssues");
            case APP_ADS_TXT_CROSS_CHECK -> Set.of("domain", "missingDomains");
            case BINARY_HYGIENE_CHECK_FLAG, BINARY_HYGIENE_CHECK_SDK_FLAG -> Set.of("hygieneDetail");
            case DEBUG_SIGN_DEV_ENDPOINT -> Set.of("debugIssues");
            case DEEP_LINK_PROBE -> Set.of("reason", "wellKnownUrl");
            case DEEPLINK_SCHEME_AUDIT -> Set.of("deepLinkIssues");
            case ELF_16KB_CHECK -> Set.of("unalignedCount", "unalignedLibs");
            case EXPORTED_COMPONENT_CHECK -> Set.of("exportedComponents", "exportedCount");
            case FAMILIES_ADS_WHITELIST -> Set.of("nonCertifiedSdks");
            case FORBIDDEN_PERMISSION -> Set.of("matchedPermissions");
            case GOOGLE_ASI_VULNERABILITY_FORBID_ASI_VULNERABILITIES, GOOGLE_ASI_VULNERABILITY_INCLUDE_KEYWORDS -> Set.of("asiFindings");
            case IOS_LOCAL_NETWORK -> Set.of("bonjourServices");
            case IOS_SDK_SIGNATURE -> Set.of("unsignedFrameworks");
            case METADATA_PROMOTIONAL_CHECK -> Set.of("matchedPromoTerms");
            case METADATA_TERMS_CHECK_FORBID_CROSS_PLATFORM_NAMES, METADATA_TERMS_CHECK_FORBIDDEN_TERMS -> Set.of("matchedTerms");
            case MIN_IOS_OS_VERSION -> Set.of("currentMinOs", "requiredMinOs");
            case MIN_IOS_SDK -> Set.of("currentIosSdk", "minIosSdk");
            case MIN_SDK_VERSION_CHECK_DETECTED_SDKS, MIN_SDK_VERSION_SDK_CODE -> Set.of("outdatedSdks");
            case MIN_TARGET_SDK -> Set.of("currentSdk", "minTargetSdk");
            case SDK_CONFLICT_ENTITLEMENTS, SDK_CONFLICT_REGIONAL,
                    SDK_CONFLICT_CATEGORY_FLAG, SDK_CONFLICT_CATEGORY, SDK_CONFLICT_ENTITLEMENT, SDK_CONFLICT_FLAG_EXEMPTION, SDK_CONFLICT_GOODS -> Set.of("detectedSdks");
            case MISSING_ENTITLEMENT_DETECT_ANY_ENTITLEMENT -> Set.of("matchedEntitlements");
            case MISSING_MANIFEST_KEY_PLIST -> Set.of("missingKey");
            case MISSING_PURPOSE_STRING -> Set.of("missingPurposeStrings");
            case PCI_DSS_TRANSPORT -> Set.of("pciIssues");
            case PLAY_ORG_ACCOUNT_REQUIRED, VERTICAL_COMPLIANCE_CHECK -> Set.of("verticals");
            case PLIST_DESCRIPTION_QUALITY -> Set.of("weakKeys");
            case PRIVACY_ENTITY_CONSISTENCY -> Set.of("missingEntityInfo");
            case PRIVACY_POLICY_PROBE -> Set.of("privacyPolicyUrl", "reason");
            case PRIVACY_POLICY_SDK_CONSISTENCY -> Set.of("undisclosedSdks");
            case PRIVATE_API_CHECK -> Set.of("privateSymbols");
            case PROMINENT_DISCLOSURE -> Set.of("sensitivePermissions");
            case REGIONAL_EXTERNAL_PAYMENT -> Set.of("region", "requirement");
            case REQUIRED_REASON_API_CHECK_DETECTED, REQUIRED_REASON_API_CHECK_TARGET_CATEGORY -> Set.of("missingCategories");
            case SCHEME_CHECK_VALUES, SCHEME_CHECK_GOODS -> Set.of("matchedValues");
            case SECRET_LEAK_CHECK_FORBID_CLIENT_SIDE_SECRETS, SECRET_LEAK_CHECK_INCLUDE_KEYWORDS -> Set.of("secretList");
            case STORE_API_PROBE_CHECK_APPLE -> Set.of("unsubmittedProducts");
            case STORE_API_PROBE_CHECK_GOOGLE -> Set.of("vitalsBreaches");
            case SUPPORT_URL_PROBE -> Set.of("supportUrlError");
            case TEMPLATE_SPAM_CHECK -> Set.of("spamIndicators");
            case TRADEMARK_IMPERSONATION_CHECK -> Set.of("matchedBrands");
            default -> Set.of();
        };
    }
}
