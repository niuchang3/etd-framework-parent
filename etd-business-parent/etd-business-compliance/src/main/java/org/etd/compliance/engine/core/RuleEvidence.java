package org.etd.compliance.engine.core;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.etd.compliance.engine.constant.CollectionStatus;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.constant.EvidenceCode;
import org.etd.compliance.engine.constant.EvidenceScope;
import org.etd.compliance.engine.constant.RuleConditionField;
import org.etd.compliance.engine.evaluator.RuleConditions;
import org.etd.compliance.engine.evaluator.RuleContext;
import org.etd.compliance.engine.model.EvidenceIndex;
import org.etd.compliance.engine.model.RuleDefinitionModel;
import org.etd.compliance.engine.model.ScanEvidence;
import org.etd.compliance.engine.model.ScanFacts;

/** 按评估器和规则条件声明所依赖的证据，供判定与报告共用。 */
final class RuleEvidence {

    private static final List<String> FLAG_FIELDS = List.of("whenQuestionnaireTrue", "requireQuestionnaireTrue",
            "forbiddenTrueFlag", "forbiddenTrueConfigKey", "requireFlagFalse", "unlessFlagTrue", "checkField");
    private static final List<String> SDK_FIELDS = List.of("hasSdkCode", "hasAnySdk", "hasSdkCategory",
            "whenHasAnySdkCategory", "whenHasSdkCategory");
    private static final Map<String, List<EvidenceCode>> FIELDS = Map.ofEntries(
            Map.entry(ComplianceEngineConstant.EVAL_MIN_TARGET_SDK,
                    List.of(EvidenceCode.TARGET_SDK_VERSION)),
            Map.entry(ComplianceEngineConstant.EVAL_MIN_SDK_VERSION,
                    List.of(EvidenceCode.RAW_DEPENDENCIES)),
            Map.entry(ComplianceEngineConstant.EVAL_MISSING_ENTITLEMENT,
                    List.of(EvidenceCode.ENTITLEMENTS)),
            Map.entry(ComplianceEngineConstant.EVAL_SDK_CONFLICT,
                    List.of(EvidenceCode.RAW_DEPENDENCIES)),
            Map.entry(ComplianceEngineConstant.EVAL_APP_ADS_TXT_CROSS_CHECK,
                    List.of(EvidenceCode.RAW_DEPENDENCIES, EvidenceCode.DEVELOPER_DOMAIN, EvidenceCode.ADS_FILE)),
            Map.entry(ComplianceEngineConstant.EVAL_MISSING_SKADNETWORK,
                    List.of(EvidenceCode.RAW_DEPENDENCIES, EvidenceCode.MANIFEST_KEYS, EvidenceCode.SKADNETWORK_IDS)),
            Map.entry(ComplianceEngineConstant.EVAL_FORBIDDEN_PERMISSION,
                    List.of(EvidenceCode.PERMISSIONS)),
            Map.entry(ComplianceEngineConstant.EVAL_NATIVE_LIB_CHECK,
                    List.of(EvidenceCode.HAS_NATIVE_SO_LIBS, EvidenceCode.NATIVE_ABIS)),
            Map.entry(ComplianceEngineConstant.EVAL_AD_ID_POLICY_CHECK,
                    List.of(EvidenceCode.PERMISSIONS, EvidenceCode.TARGETS_CHILDREN_UNDER13, EvidenceCode.TARGET_SDK_VERSION, EvidenceCode.RAW_DEPENDENCIES)),
            Map.entry(ComplianceEngineConstant.EVAL_PLIST_DESCRIPTION_QUALITY,
                    List.of(EvidenceCode.MANIFEST_KEYS)),
            Map.entry(ComplianceEngineConstant.EVAL_MIN_IOS_SDK,
                    List.of(EvidenceCode.IOS_BUILD_SDK_VERSION)),
            Map.entry(ComplianceEngineConstant.EVAL_REQUIRED_REASON_API_CHECK,
                    List.of(EvidenceCode.HAS_PRIVACY_MANIFEST, EvidenceCode.DECLARED_REQUIRED_REASON_APIS, EvidenceCode.DETECTED_REQUIRED_REASON_APIS, EvidenceCode.RAW_DEPENDENCIES)),
            Map.entry(ComplianceEngineConstant.EVAL_PRIVACY_POLICY_PROBE,
                    List.of(EvidenceCode.PRIVACY_POLICY_URL, EvidenceCode.PRIVACY_PAGE)),
            Map.entry(ComplianceEngineConstant.EVAL_SECRET_LEAK_CHECK,
                    List.of(EvidenceCode.DETECTED_SECRET_TYPES)),
            Map.entry(ComplianceEngineConstant.EVAL_EXPORTED_COMPONENT_CHECK,
                    List.of(EvidenceCode.UNPROTECTED_EXPORTED_COMPONENTS)),
            Map.entry(ComplianceEngineConstant.EVAL_DEBUG_SIGN_DEV_ENDPOINT,
                    List.of(EvidenceCode.DEBUG_SIGNED, EvidenceCode.DEV_ENDPOINTS)),
            Map.entry(ComplianceEngineConstant.EVAL_ELF_16KB_CHECK,
                    List.of(EvidenceCode.UNALIGNED16_KB_SO_LIBS)),
            Map.entry(ComplianceEngineConstant.EVAL_DEEP_LINK_PROBE,
                    List.of(EvidenceCode.DEVELOPER_DOMAIN, EvidenceCode.DEEP_LINK_FILE)),
            Map.entry(ComplianceEngineConstant.EVAL_METADATA_TERMS_CHECK,
                    List.of(EvidenceCode.STORE_TITLE, EvidenceCode.APP_DISPLAY_NAME, EvidenceCode.STORE_DESCRIPTION_TEXT)),
            Map.entry(ComplianceEngineConstant.EVAL_VERTICAL_COMPLIANCE_CHECK,
                    List.of(EvidenceCode.VERTICAL_CATEGORIES, EvidenceCode.PERMISSIONS)),
            Map.entry(ComplianceEngineConstant.EVAL_DEEPLINK_SCHEME_AUDIT,
                    List.of(EvidenceCode.REGISTERED_URL_SCHEMES, EvidenceCode.UNVERIFIED_HTTP_LINK_HOSTS)),
            Map.entry(ComplianceEngineConstant.EVAL_FAMILIES_ADS_WHITELIST,
                    List.of(EvidenceCode.TARGETS_CHILDREN_UNDER13, EvidenceCode.RAW_DEPENDENCIES)),
            Map.entry(ComplianceEngineConstant.EVAL_AD_TEST_MODE_CHECK,
                    List.of(EvidenceCode.AD_TEST_MODE_INDICATORS)),
            Map.entry(ComplianceEngineConstant.EVAL_PRIVACY_SANDBOX_ADATTRIBUTION,
                    List.of(EvidenceCode.RAW_DEPENDENCIES)),
            Map.entry(ComplianceEngineConstant.EVAL_REGIONAL_EXTERNAL_PAYMENT,
                    List.of(EvidenceCode.BUSINESS_GOODS_TYPE, EvidenceCode.TARGET_MARKETS, EvidenceCode.RAW_DEPENDENCIES)),
            Map.entry(ComplianceEngineConstant.EVAL_IOS_SDK_SIGNATURE,
                    List.of(EvidenceCode.UNSIGNED_SDK_FRAMEWORKS)),
            Map.entry(ComplianceEngineConstant.EVAL_IOS_LOCAL_NETWORK,
                    List.of(EvidenceCode.BONJOUR_SERVICES, EvidenceCode.MANIFEST_KEYS)),
            Map.entry(ComplianceEngineConstant.EVAL_ANDROID_FGS_MATCH,
                    List.of(EvidenceCode.PERMISSIONS, EvidenceCode.FOREGROUND_SERVICE_TYPES, EvidenceCode.HAS_SERVICE_MISSING_FGS_TYPE)),
            Map.entry(ComplianceEngineConstant.EVAL_ANDROID_EDGE_LARGE_SCREEN,
                    List.of(EvidenceCode.LOCKS_ORIENTATION_OR_NON_RESIZABLE)),
            Map.entry(ComplianceEngineConstant.EVAL_ANDROID_SAFETYNET,
                    List.of(EvidenceCode.USES_DEPRECATED_SAFETY_NET)),
            Map.entry(ComplianceEngineConstant.EVAL_MIN_IOS_OS_VERSION,
                    List.of(EvidenceCode.IOS_MINIMUM_OS_VERSION)),
            Map.entry(ComplianceEngineConstant.EVAL_PRIVACY_POLICY_SDK_CONSISTENCY,
                    List.of(EvidenceCode.RAW_DEPENDENCIES, EvidenceCode.PRIVACY_POLICY_URL, EvidenceCode.PRIVACY_PAGE)),
            Map.entry(ComplianceEngineConstant.EVAL_PROMINENT_DISCLOSURE,
                    List.of(EvidenceCode.PERMISSIONS, EvidenceCode.HAS_PROMINENT_DISCLOSURE)),
            Map.entry(ComplianceEngineConstant.EVAL_PRIVATE_API_CHECK,
                    List.of(EvidenceCode.DETECTED_PRIVATE_API_SYMBOLS)),
            Map.entry(ComplianceEngineConstant.EVAL_TEMPLATE_SPAM_CHECK,
                    List.of(EvidenceCode.TEMPLATE_SPAM_INDICATORS)),
            Map.entry(ComplianceEngineConstant.EVAL_PUSH_NOTIFICATION_PERM,
                    List.of(EvidenceCode.RAW_DEPENDENCIES, EvidenceCode.PERMISSIONS, EvidenceCode.TARGET_SDK_VERSION)),
            Map.entry(ComplianceEngineConstant.EVAL_GOOGLE_ASI_VULNERABILITY,
                    List.of(EvidenceCode.ASI_SECURITY_FINDINGS)),
            Map.entry(ComplianceEngineConstant.EVAL_PLAY_ORG_ACCOUNT_REQUIRED,
                    List.of(EvidenceCode.IS_NEW_PERSONAL_PLAY_ACCOUNT, EvidenceCode.VERTICAL_CATEGORIES, EvidenceCode.PERMISSIONS)),
            Map.entry(ComplianceEngineConstant.EVAL_AAB_BASE_SIZE_LIMIT,
                    List.of(EvidenceCode.BASE_MODULE_DOWNLOAD_BYTES)),
            Map.entry(ComplianceEngineConstant.EVAL_MISSING_PURPOSE_STRING,
                    List.of(EvidenceCode.MISSING_PURPOSE_STRINGS)),
            Map.entry(ComplianceEngineConstant.EVAL_PCI_DSS_TRANSPORT,
                    List.of(EvidenceCode.RAW_DEPENDENCIES, EvidenceCode.ASI_SECURITY_FINDINGS)),
            Map.entry(ComplianceEngineConstant.EVAL_BINARY_HYGIENE_CHECK,
                    List.of(EvidenceCode.BINARY_HYGIENE_FLAGS)),
            Map.entry(ComplianceEngineConstant.EVAL_TRADEMARK_IMPERSONATION_CHECK,
                    List.of(EvidenceCode.STORE_TITLE, EvidenceCode.APP_DISPLAY_NAME, EvidenceCode.STORE_DESCRIPTION_TEXT)),
            Map.entry(ComplianceEngineConstant.EVAL_METADATA_PROMOTIONAL_CHECK,
                    List.of(EvidenceCode.STORE_TITLE, EvidenceCode.APP_DISPLAY_NAME)),
            Map.entry(ComplianceEngineConstant.EVAL_PRIVACY_ENTITY_CONSISTENCY,
                    List.of(EvidenceCode.PRIVACY_POLICY_URL, EvidenceCode.PRIVACY_PAGE, EvidenceCode.DEVELOPER_ENTITY_NAME, EvidenceCode.DEVELOPER_CONTACT_EMAIL)),
            Map.entry(ComplianceEngineConstant.EVAL_AD_LANDING_PAGE_PROBE,
                    List.of(EvidenceCode.AD_LANDING_PAGE_URL, EvidenceCode.LANDING_PAGE)),
            Map.entry(ComplianceEngineConstant.EVAL_AD_COPY_POLICY_CHECK,
                    List.of(EvidenceCode.AD_COPY_TEXT)),
            Map.entry(ComplianceEngineConstant.EVAL_SUPPORT_URL_PROBE,
                    List.of(EvidenceCode.SUPPORT_URL, EvidenceCode.SUPPORT_PAGE)));

    private RuleEvidence() {
    }

    /** 单凭非 HTTPS 地址即可判定协议要求，网页探测失败不应覆盖已知事实。 */
    static Set<EvidenceCode> resolveCodes(RuleDefinitionModel rule, ScanFacts facts) {
        Set<EvidenceCode> fields = resolveCodes(rule, facts.getPlatform());
        if (ComplianceEngineConstant.EVAL_PRIVACY_POLICY_PROBE.equals(rule.getEvaluatorType())
                && RuleConditions.insecurePolicyUrl(facts)) {
            fields.remove(EvidenceCode.PRIVACY_PAGE);
        }
        return fields;
    }

    /** 区域限制和问卷条件由规则配置决定，不能向全部规则附加相同的必填项。 */
    static Set<EvidenceCode> resolveCodes(RuleDefinitionModel rule, String platform) {
        Set<EvidenceCode> codes = EnumSet.noneOf(EvidenceCode.class);
        String type = rule.getEvaluatorType();
        JsonNode condition = rule.getCondition();
        if (type == null || condition == null) {
            return codes;
        }
        codes.addAll(FIELDS.getOrDefault(type, List.of()));
        if (rule.getTargetMarkets() != null && !rule.getTargetMarkets().isEmpty()
                && !rule.getTargetMarkets().contains(ComplianceEngineConstant.MARKET_GLOBAL)) {
            codes.add(EvidenceCode.TARGET_MARKETS);
        }
        for (String key : FLAG_FIELDS) {
            if (condition.has(key)) {
                codes.add(EvidenceCode.fromCode(condition.path(key).asText()));
            }
        }
        for (String key : SDK_FIELDS) {
            if (condition.has(key)) {
                codes.add(EvidenceCode.RAW_DEPENDENCIES);
            }
        }
        boolean android = ComplianceEngineConstant.PLATFORM_ANDROID.equalsIgnoreCase(platform);
        addConditionFields(condition, codes, android);
        if (condition.path(RuleConditionField.SKIP_WHEN_BINARY_MODE.getCode()).asBoolean()) {
            codes.add(EvidenceCode.UNALIGNED16_KB_SO_LIBS);
        }
        addPlatformFields(type, condition, codes, android);
        return codes;
    }

    private static void addConditionFields(JsonNode condition, Set<EvidenceCode> codes, boolean android) {
        String iosTrigger = RuleConditionField.WHEN_IOS_FLAG_TRUE.getCode();
        if (!android && condition.has(iosTrigger)) {
            codes.add(EvidenceCode.fromCode(condition.path(iosTrigger).asText()));
        }
        if (condition.has("whenVerticalCategory")) {
            codes.add(EvidenceCode.VERTICAL_CATEGORIES);
        }
        if (condition.has("whenHasBackgroundLocation")) {
            codes.add(android ? EvidenceCode.PERMISSIONS : EvidenceCode.BACKGROUND_MODES);
        }
        if (condition.has("businessGoodsType") || condition.has("onlyForGoodsType")) {
            codes.add(EvidenceCode.BUSINESS_GOODS_TYPE);
        }
        if (condition.has("unlessHasEntitlements") || condition.has("unlessHasEntitlement")) {
            codes.add(EvidenceCode.ENTITLEMENTS);
        }
        if (condition.has("unlessFlagMarkets")) {
            codes.add(EvidenceCode.TARGET_MARKETS);
        }
        if (condition.has("forbiddenAdMobAppIdPrefix")) {
            codes.add(EvidenceCode.AD_MOB_APP_ID);
        }
        if (condition.has("requiredPlistKeys")) {
            codes.add(EvidenceCode.MANIFEST_KEYS);
        }
        if (condition.has("requireCmpForSdks") || condition.has("requireCmpForCategories")
                || condition.has("requireConsentModeV2ForSdks")) {
            codes.add(EvidenceCode.RAW_DEPENDENCIES);
            codes.add(EvidenceCode.HAS_CONSENT_MODE_V2_KEYS);
        }
    }

    private static void addPlatformFields(String type, JsonNode condition, Set<EvidenceCode> codes, boolean android) {
        switch (type) {
            case ComplianceEngineConstant.EVAL_REGIONAL_EXTERNAL_PAYMENT ->
                    codes.add(android ? EvidenceCode.HAS_GOOGLE_EXTERNAL_BILLING_DECLARED : EvidenceCode.ENTITLEMENTS);
            case ComplianceEngineConstant.EVAL_PRIVACY_SANDBOX_ADATTRIBUTION ->
                    codes.add(android ? EvidenceCode.PERMISSIONS : EvidenceCode.MANIFEST_KEYS);
            case ComplianceEngineConstant.EVAL_STORE_API_PROBE_CHECK -> {
                boolean apple = ComplianceEngineConstant.CHECK_APPLE_IAP.equals(condition.path("checkType").asText());
                if (apple) {
                    codes.add(EvidenceCode.STORE_PRODUCTS);
                    codes.add(EvidenceCode.REVIEW_IAP_PRODUCT_IDS);
                    codes.add(EvidenceCode.HAS_IAP_PRODUCTS_SUBMITTED_VERIFIED);
                } else {
                    codes.add(EvidenceCode.STORE_VITALS);
                }
            }
            case ComplianceEngineConstant.EVAL_PCI_DSS_TRANSPORT -> {
                if (android) {
                    codes.add(EvidenceCode.DEBUGGABLE);
                    codes.add(EvidenceCode.USES_CLEARTEXT_TRAFFIC);
                } else {
                    codes.add(EvidenceCode.ATS_ALLOWS_ARBITRARY_LOADS);
                }
            }
            default -> { /* 其他评估器使用固定字段及条件字段。 */ }
        }
    }

    /** 按本条规则的实际依赖检查采集限制。空表示不额外限制，仍需核对字段与业务条件。 */
    static Optional<CheckReason> checkCollection(RuleContext context) {
        EvidenceIndex index = context.facts().getEvidence();
        boolean partial = context.evidenceCodes().contains(EvidenceCode.RAW_DEPENDENCIES)
                && (index.isAmbiguousDependencies() || index.hasScopedDependencies());
        for (EvidenceCode code : context.evidenceCodes()) {
            CollectionStatus status = index.status(code);
            if (status == CollectionStatus.CONFLICT) {
                return Optional.of(CheckReason.CONFLICT);
            }
            if (status == CollectionStatus.COLLECTION_FAILED) {
                return Optional.of(CheckReason.COLLECTION);
            }
            partial |= status == CollectionStatus.PARTIAL;
        }
        if (partial || outsideCollectorScope(context, index)) {
            return Optional.of(CheckReason.PARTIAL);
        }
        return Optional.empty();
    }

    /** 浏览器完整收集了其支持的标记，不能据此排除仅外部采集器可核实的问题。 */
    private static boolean outsideCollectorScope(RuleContext context, EvidenceIndex index) {
        if (!context.evidenceCodes().contains(EvidenceCode.BINARY_HYGIENE_FLAGS)) {
            return false;
        }
        String flag = context.rule().getCondition().path(RuleConditionField.FLAG_CODE.getCode()).asText();
        if (!RuleReachability.requiresExternalCollector(flag)) {
            return false;
        }
        for (ScanEvidence item : index.getObservations()) {
            if (item.evidenceCode() == EvidenceCode.BINARY_HYGIENE_FLAGS && item.currentBuild()
                    && item.collectionStatus() == CollectionStatus.COMPLETE
                    && item.collectionScope() == EvidenceScope.EXTERNAL_CHECKS) {
                return false;
            }
        }
        return true;
    }
}
