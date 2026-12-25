package org.etd.compliance.engine.evaluator;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Locale;
import org.etd.compliance.engine.constant.EvidenceCode;
import org.etd.compliance.engine.controller.vo.DetectedSdkVO;
import org.etd.compliance.engine.model.ScanFacts;

/** 供规则适用性和领域判断共用的问卷、平台与 SDK 匹配条件。 */
public final class RuleConditions {

    private RuleConditions() {
    }

    /**
     * 按证据编码读取已归并的开关。集中列出允许问卷条件引用的布尔字段。
     * @param request 当前构建事实
     * @param fieldName 规则指定的字段编码
     * @return 实际开关值，未作答时为空
     * @throws IllegalArgumentException 字段未注册或不是支持的问卷开关
     */
    public static Boolean readBooleanFlag(ScanFacts request, String fieldName) {
        return switch (EvidenceCode.fromCode(fieldName)) {
            case SUPPORTS_ACCOUNT_CREATION -> request.getSupportsAccountCreation();
            case HAS_ACCOUNT_DELETION_FLOW -> request.getHasAccountDeletionFlow();
            case HAS_MONETIZATION -> request.getHasMonetization();
            case HAS_DSA_TRADER_VERIFIED -> request.getHasDsaTraderVerified();
            case TARGETS_CHILDREN_UNDER13 -> request.getTargetsChildrenUnder13();
            case DEBUGGABLE -> request.getDebuggable();
            case USES_CLEARTEXT_TRAFFIC -> request.getUsesCleartextTraffic();
            case ALLOW_BACKUP -> request.getAllowBackup();
            case ATS_ALLOWS_ARBITRARY_LOADS -> request.getAtsAllowsArbitraryLoads();
            case USES_THIRD_PARTY_PRIMARY_LOGIN -> request.getUsesThirdPartyPrimaryLogin();
            case HAS_APPLE_LOGIN_EXCEPTION -> request.getHasAppleLoginException();
            case HAS_EQUIVALENT_LOGIN -> request.getHasEquivalentLogin();
            case USES_WEB_ACCOUNT_DELETION -> request.getUsesWebAccountDeletion();
            case HAS_IAP_IN_RELEASE -> request.getHasIapInRelease();
            case HAS_SUBSCRIPTION_MODEL -> request.getHasSubscriptionModel();
            case HAS_RESTORE_PURCHASES_VERIFIED -> request.getHasRestorePurchasesVerified();
            case META_LDU_ENABLED -> request.getMetaLduEnabled();
            case HAS_UGC_OR_AI_CONTENT -> request.getHasUgcOrAiContent();
            case HAS_CONTENT_MODERATION_FLOW -> request.getHasContentModerationFlow();
            case US_PRIVACY_SIGNAL_CONFIGURED -> request.getUsPrivacySignalConfigured();
            case HAS_X_ADS_PRIVACY_SIGNALS -> request.getHasXAdsPrivacySignals();
            case USES_STORE_KIT1 -> request.getUsesStoreKit1();
            case HAS_ASSN_V2_CONFIGURED -> request.getHasAssnV2Configured();
            case HAS_EAA_ACCESSIBILITY_CHECKED -> request.getHasEaaAccessibilityChecked();
            case IS_WEB_VIEW_WRAPPER -> request.getIsWebViewWrapper();
            case HAS_DEMO_ACCOUNT_READY -> request.getHasDemoAccountReady();
            case IDFA_COLLECTED_AFTER_ATT -> request.getIdfaCollectedAfterAtt();
            case IS_NEW_PERSONAL_PLAY_ACCOUNT -> request.getIsNewPersonalPlayAccount();
            case HAS_AI_DATA_SHARING_DISCLOSURE -> request.getHasAiDataSharingDisclosure();
            case REQUIRES_LOGIN_WITHOUT_GUEST_MODE -> request.getRequiresLoginWithoutGuestMode();
            case IOS_ICON_HAS_ALPHA_CHANNEL -> request.getIosIconHasAlphaChannel();
            case HAS_PROMINENT_DISCLOSURE -> request.getHasProminentDisclosure();
            case HAS_MINI_APPS_OR_DYNAMIC_CODE -> request.getHasMiniAppsOrDynamicCode();
            case HAS_MINI_APP_COMPLIANCE_READY -> request.getHasMiniAppComplianceReady();
            case HAS_AGE_RESTRICTED_CONTENT -> request.getHasAgeRestrictedContent();
            case HAS_AGE_ASSURANCE_READY -> request.getHasAgeAssuranceReady();
            case HAS_EU_AI_ACT_COMPLIANCE -> request.getHasEuAiActCompliance();
            case HAS_UK_AADC_COMPLIANCE -> request.getHasUkAadcCompliance();
            case HAS_WA_MHMDA_COMPLIANCE -> request.getHasWaMhmdaCompliance();
            case HAS_BR_LGPD_COMPLIANCE -> request.getHasBrLgpdCompliance();
            case HAS_JP_APPI_COMPLIANCE -> request.getHasJpAppiCompliance();
            case HAS_SEA_PDPA_COMPLIANCE -> request.getHasSeaPdpaCompliance();
            case HAS_KR_PIPA_COMPLIANCE -> request.getHasKrPipaCompliance();
            case HAS_IN_DPDP_COMPLIANCE -> request.getHasInDpdpCompliance();
            case HAS_SA_PDPL_COMPLIANCE -> request.getHasSaPdplCompliance();
            case HAS_GOOGLE_EXTERNAL_BILLING_DECLARED -> request.getHasGoogleExternalBillingDeclared();
            case HAS_SCA3DS2_VERIFIED -> request.getHasSca3ds2Verified();
            case HAS_XDEVELOPER_POLICY_COMPLIANCE -> request.getHasXDeveloperPolicyCompliance();
            case HAS_CA_PIPEDA_COMPLIANCE -> request.getHasCaPipedaCompliance();
            case HAS_AU_PRIVACY_ACT_COMPLIANCE -> request.getHasAuPrivacyActCompliance();
            case HAS_AE_PDPL_COMPLIANCE -> request.getHasAePdplCompliance();
            case HAS_CH_FADP_COMPLIANCE -> request.getHasChFadpCompliance();
            case HAS_US_GPC_SIGNAL_SUPPORT -> request.getHasUsGpcSignalSupport();
            case HAS_UK_ONLINE_SAFETY_COMPLIANCE -> request.getHasUkOnlineSafetyCompliance();
            case HAS_EU_DATA_ACT_COMPLIANCE -> request.getHasEuDataActCompliance();
            case HAS_PLAY_CSAE_COMPLIANCE -> request.getHasPlayCsaeCompliance();
            case HAS_PARENTAL_GATE_VERIFIED -> request.getHasParentalGateVerified();
            case HAS_LOOT_BOX_ODDS_DISCLOSED -> request.getHasLootBoxOddsDisclosed();
            case HAS_SUBSCRIPTION_CANCEL_TRANSPARENCY -> request.getHasSubscriptionCancelTransparency();
            case HAS_BACKGROUND_LOCATION_DISCLAIMER -> request.getHasBackgroundLocationDisclaimer();
            case HAS_PLAY_DATA_SAFETY_SYNCED -> request.getHasPlayDataSafetySynced();
            case HAS_APPLE_NUTRITION_LABEL_SYNCED -> request.getHasAppleNutritionLabelSynced();
            case HAS_REFUND_POLICY_URL_READY -> request.getHasRefundPolicyUrlReady();
            case HAS_AD_EXPERIENCE_POLICY_VERIFIED -> request.getHasAdExperiencePolicyVerified();
            case HAS_PLAY_FAMILIES_AGE_SCREEN -> request.getHasPlayFamiliesAgeScreen();
            case HAS_CRYPTO_LICENSE_VERIFIED -> request.getHasCryptoLicenseVerified();
            case HAS_FINANCIAL_APR_DISCLOSED -> request.getHasFinancialAprDisclosed();
            case HAS_MEDICAL_DISCLAIMER_READY -> request.getHasMedicalDisclaimerReady();
            case HAS_ACCOUNT_DELETION_WEB_URL -> request.getHasAccountDeletionWebUrl();
            case HAS_IAP_PRODUCTS_SUBMITTED_VERIFIED -> request.getHasIapProductsSubmittedVerified();
            case REQUIRES_PUSH_NOTIFICATION_TO_USE -> request.getRequiresPushNotificationToUse();
            case BLOCKS_APP_WHEN_PERMISSION_DENIED -> request.getBlocksAppWhenPermissionDenied();
            case DECLARES_IPAD_SUPPORT -> request.getDeclaresIpadSupport();
            case HAS_IPAD_LAYOUT_VERIFIED -> request.getHasIpadLayoutVerified();
            case HAS_PLAY_ACCOUNT_HOLD_VERIFIED -> request.getHasPlayAccountHoldVerified();
            case HAS_INCENTIVIZED_REVIEW_OR_DECEPTIVE_ADS -> request.getHasIncentivizedReviewOrDeceptiveAds();
            default -> throw new IllegalArgumentException("未注册的问卷字段");
        };
    }

    static boolean hasBackgroundLocationUsage(ScanFacts request) {
        if (hasPermission(request, "android.permission.ACCESS_BACKGROUND_LOCATION")) {
            return true;
        }
        if (request.getBackgroundModes() != null) {
            for (String mode : request.getBackgroundModes()) {
                if ("location".equalsIgnoreCase(mode)) {
                    return true;
                }
            }
        }
        return false;
    }

    static boolean hasVerticalCategory(ScanFacts request, String targetCategory) {
        if (targetCategory == null || targetCategory.isBlank()) {
            return false;
        }
        if (request.getVerticalCategories() != null) {
            for (String v : request.getVerticalCategories()) {
                if (targetCategory.equalsIgnoreCase(v)) {
                    return true;
                }
            }
        }
        if ("HEALTH".equalsIgnoreCase(targetCategory) && request.getPermissions() != null) {
            for (String perm : request.getPermissions()) {
                if (perm != null && perm.toLowerCase(Locale.ROOT).startsWith("android.permission.health.")) {
                    return true;
                }
            }
        }
        return false;
    }

    static boolean hasPermission(ScanFacts request, String permission) {
        if (request.getPermissions() == null) {
            return false;
        }
        for (String p : request.getPermissions()) {
            if (permission.equalsIgnoreCase(p)) {
                return true;
            }
        }
        return false;
    }

    static boolean hasSdkCategory(List<DetectedSdkVO> sdks, String category) {
        for (DetectedSdkVO sdk : sdks) {
            if (category.equalsIgnoreCase(sdk.getSdkCategory())) {
                return true;
            }
        }
        return false;
    }

    static boolean hasSdkCode(List<DetectedSdkVO> sdks, String code) {
        for (DetectedSdkVO sdk : sdks) {
            if (code.equalsIgnoreCase(sdk.getSdkCode())) {
                return true;
            }
        }
        return false;
    }

    static boolean hasAnySdkCode(List<DetectedSdkVO> sdks, JsonNode codeArray) {
        if (codeArray == null || !codeArray.isArray()) {
            return false;
        }
        for (JsonNode node : codeArray) {
            if (hasSdkCode(sdks, node.asText())) {
                return true;
            }
        }
        return false;
    }

    static boolean hasAnySdkCategory(List<DetectedSdkVO> sdks, JsonNode categoryArray) {
        if (categoryArray == null || !categoryArray.isArray()) {
            return false;
        }
        for (JsonNode node : categoryArray) {
            if (hasSdkCategory(sdks, node.asText())) {
                return true;
            }
        }
        return false;
    }

    static boolean hasEntitlement(ScanFacts request, String entitlement) {
        if (request.getEntitlements() == null) {
            return false;
        }
        for (String item : request.getEntitlements()) {
            if (entitlement.equalsIgnoreCase(item)) {
                return true;
            }
        }
        return false;
    }

    static boolean containsMarket(List<String> markets, String target) {
        for (String m : markets) {
            if (target.equalsIgnoreCase(m)) {
                return true;
            }
        }
        return false;
    }

    static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    /** 已提供非 HTTPS 地址时，单凭地址即可判定，不再要求页面响应。 */
    public static boolean insecurePolicyUrl(ScanFacts request) {
        String url = request.getPrivacyPolicyUrl();
        return !isBlank(url) && !url.trim().toLowerCase(Locale.ROOT).startsWith("https://");
    }
}
