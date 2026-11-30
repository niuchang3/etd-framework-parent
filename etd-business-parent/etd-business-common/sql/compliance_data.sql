/*==============================================================*/
/* 合规扫描发动机首批初始化元数据（PostgreSQL）。                  */
/* 在目标合规数据库完成 compliance.sql 后显式执行一次。            */
/* 规则与 SDK 映射于 2026-11-29 对照官方公开文档整理核对。          */
/*==============================================================*/

begin;

/*==============================================================*/
/* 1. 初始规则集发布版本                                         */
/*==============================================================*/
insert into compliance_rule_release (id, create_time, create_by, update_time, update_by, data_status, del_flag, version,
                                     release_version, release_status, change_summary, source_commit, published_at)
values (2200000000000000001, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
        '2026.11.1', 'PUBLISHED',
        'Initial baseline: Top 15 mobile SDK fingerprints, 14 P0 compliance rules (en/zh), and 10 official policy sources.',
        'baseline-2026-11-29', '2026-11-29 00:00:00.000000+08:00');

/*==============================================================*/
/* 2. 首批 15 个核心出海 SDK 指纹与隐私/广告映射目录              */
/*==============================================================*/
insert into compliance_sdk_catalog (id, create_time, create_by, update_time, update_by, data_status, del_flag, version,
                                    sdk_code, sdk_name, sdk_category, fingerprints_json, min_compliant_version_json,
                                    app_ads_txt_domain, apple_privacy_manifest_json, google_data_safety_json,
                                    skadnetwork_ids_json, official_doc_url, data_safety_doc_url, source_repo_url,
                                    verified_at, sort)
values
-- 1. Google AdMob
(2201000000000000001, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'google_admob', 'Google AdMob (Mobile Ads)', 'AD_NETWORK',
 '{"iosFrameworks":["GoogleMobileAds"],"iosPodsOrSpm":["Google-Mobile-Ads-SDK","swift-package-manager-google-mobile-ads"],"androidMetaInfPrefixes":["com.google.android.gms_play-services-ads"],"androidManifestPrefixes":["com.google.android.gms.ads."],"flutterPubPackages":["google_mobile_ads"],"npmPackages":["react-native-google-mobile-ads"]}'::jsonb,
 '{"ios":"11.2.0","android":"23.0.0"}'::jsonb,
 'google.com',
 '{"collectedDataTypes":[{"type":"NSPrivacyCollectedDataTypeDeviceID","linked":false,"tracking":true,"purposes":["NSPrivacyCollectedDataTypePurposeThirdPartyAdvertising"]},{"type":"NSPrivacyCollectedDataTypeProductInteraction","linked":false,"tracking":false,"purposes":["NSPrivacyCollectedDataTypePurposeAnalytics","NSPrivacyCollectedDataTypePurposeThirdPartyAdvertising"]},{"type":"NSPrivacyCollectedDataTypeCrashData","linked":false,"tracking":false,"purposes":["NSPrivacyCollectedDataTypePurposeAppFunctionality"]}],"requiredReasonApis":[{"category":"NSPrivacyAccessedAPICategoryUserDefaults","reasons":["CA92.1"]},{"category":"NSPrivacyAccessedAPICategoryFileTimestamp","reasons":["C617.1"]}]}'::jsonb,
 '{"collected":["APPROXIMATE_LOCATION","DEVICE_OR_OTHER_IDS","APP_INTERACTIONS","DIAGNOSTICS","CRASH_LOGS"],"shared":["DEVICE_OR_OTHER_IDS","APP_INTERACTIONS"],"purposes":["ADVERTISING_OR_MARKETING","ANALYTICS","FRAUD_PREVENTION"]}'::jsonb,
 '["cstr6suwn9.skadnetwork","4fzdc2evr5.skadnetwork","2fnua5tdw4.skadnetwork","ydx93a7ass.skadnetwork"]'::jsonb,
 'https://developers.google.com/admob/ios/privacy',
 'https://developers.google.com/admob/android/privacy/play-data-disclosure',
 'https://github.com/googleads/swift-package-manager-google-mobile-ads',
 '2026-11-29 00:00:00.000000+08:00', 10),

-- 2. Google UMP (CMP)
(2201000000000000002, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'google_ump', 'Google User Messaging Platform (UMP)', 'CMP',
 '{"iosFrameworks":["UserMessagingPlatform"],"iosPodsOrSpm":["GoogleUserMessagingPlatform","swift-package-manager-google-user-messaging-platform"],"androidMetaInfPrefixes":["com.google.android.ump_user-messaging-platform"],"androidManifestPrefixes":["com.google.android.ump."],"flutterPubPackages":["google_mobile_ads"],"npmPackages":["react-native-google-mobile-ads"]}'::jsonb,
 '{"ios":"2.5.0","android":"3.0.0"}'::jsonb,
 null,
 '{"collectedDataTypes":[],"requiredReasonApis":[{"category":"NSPrivacyAccessedAPICategoryUserDefaults","reasons":["CA92.1"]}]}'::jsonb,
 '{"collected":["DIAGNOSTICS"],"shared":[],"purposes":["APP_FUNCTIONALITY","FRAUD_PREVENTION"]}'::jsonb,
 '[]'::jsonb,
 'https://developers.google.com/admob/ios/privacy/gdpr',
 'https://developers.google.com/admob/android/privacy/gdpr',
 'https://github.com/googleads/swift-package-manager-google-user-messaging-platform',
 '2026-11-29 00:00:00.000000+08:00', 20),

-- 3. AppLovin MAX
(2201000000000000003, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'applovin_max', 'AppLovin MAX', 'AD_NETWORK',
 '{"iosFrameworks":["AppLovinSDK"],"iosPodsOrSpm":["AppLovinSDK"],"androidMetaInfPrefixes":["com.applovin_applovin-sdk"],"androidManifestPrefixes":["com.applovin.sdk."],"flutterPubPackages":["applovin_max"],"npmPackages":["react-native-applovin-max"]}'::jsonb,
 '{"ios":"12.4.0","android":"12.4.0"}'::jsonb,
 'applovin.com',
 '{"collectedDataTypes":[{"type":"NSPrivacyCollectedDataTypeDeviceID","linked":false,"tracking":true,"purposes":["NSPrivacyCollectedDataTypePurposeThirdPartyAdvertising"]},{"type":"NSPrivacyCollectedDataTypeAdvertisingData","linked":false,"tracking":true,"purposes":["NSPrivacyCollectedDataTypePurposeThirdPartyAdvertising"]}],"requiredReasonApis":[{"category":"NSPrivacyAccessedAPICategoryUserDefaults","reasons":["CA92.1"]},{"category":"NSPrivacyAccessedAPICategorySystemBootTime","reasons":["35F9.1"]}]}'::jsonb,
 '{"collected":["DEVICE_OR_OTHER_IDS","APP_INTERACTIONS","DIAGNOSTICS"],"shared":["DEVICE_OR_OTHER_IDS"],"purposes":["ADVERTISING_OR_MARKETING","ANALYTICS","FRAUD_PREVENTION"]}'::jsonb,
 '["ludvb6z3bs.skadnetwork","4pfyvq9l8r.skadnetwork","hs6bdukanm.skadnetwork"]'::jsonb,
 'https://developers.applovin.com/en/ios/overview/privacy',
 'https://developers.applovin.com/en/android/overview/data-and-privacy',
 'https://github.com/AppLovin/AppLovin-MAX-SDK-iOS',
 '2026-11-29 00:00:00.000000+08:00', 30),

-- 4. Unity Ads
(2201000000000000004, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'unity_ads', 'Unity Ads / LevelPlay', 'AD_NETWORK',
 '{"iosFrameworks":["UnityAds","IronSource"],"iosPodsOrSpm":["UnityAds","IronSourceSDK"],"androidMetaInfPrefixes":["com.unity3d.ads_unity-ads","com.ironsource.sdk_mediationsdk"],"androidManifestPrefixes":["com.unity3d.services.ads.","com.ironsource.mediationsdk."],"flutterPubPackages":["unity_ads_plugin"],"npmPackages":["react-native-unity-ads"]}'::jsonb,
 '{"ios":"4.12.0","android":"4.12.0"}'::jsonb,
 'unity3d.com',
 '{"collectedDataTypes":[{"type":"NSPrivacyCollectedDataTypeDeviceID","linked":false,"tracking":true,"purposes":["NSPrivacyCollectedDataTypePurposeThirdPartyAdvertising"]},{"type":"NSPrivacyCollectedDataTypePerformanceData","linked":false,"tracking":false,"purposes":["NSPrivacyCollectedDataTypePurposeAnalytics"]}],"requiredReasonApis":[{"category":"NSPrivacyAccessedAPICategoryUserDefaults","reasons":["CA92.1"]}]}'::jsonb,
 '{"collected":["DEVICE_OR_OTHER_IDS","APP_INTERACTIONS","DIAGNOSTICS"],"shared":["DEVICE_OR_OTHER_IDS"],"purposes":["ADVERTISING_OR_MARKETING","ANALYTICS"]}'::jsonb,
 '["4dzt52r2t5.skadnetwork","bvpn9ufa9b.skadnetwork","su67r6k2v3.skadnetwork"]'::jsonb,
 'https://docs.unity.com/ads/en-us/manual/GDPRCompliance',
 'https://docs.unity.com/ads/en-us/manual/GoogleDataSafety',
 'https://github.com/Unity-Technologies/unity-ads-ios',
 '2026-11-29 00:00:00.000000+08:00', 40),

-- 5. Meta Audience Network
(2201000000000000005, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'meta_audience_network', 'Meta Audience Network', 'AD_NETWORK',
 '{"iosFrameworks":["FBAudienceNetwork"],"iosPodsOrSpm":["FBAudienceNetwork"],"androidMetaInfPrefixes":["com.facebook.android_audience-network-sdk"],"androidManifestPrefixes":["com.facebook.ads."],"flutterPubPackages":["facebook_audience_network"],"npmPackages":["react-native-fbads"]}'::jsonb,
 '{"ios":"6.15.0","android":"6.17.0"}'::jsonb,
 'facebook.com',
 '{"collectedDataTypes":[{"type":"NSPrivacyCollectedDataTypeDeviceID","linked":false,"tracking":true,"purposes":["NSPrivacyCollectedDataTypePurposeThirdPartyAdvertising"]},{"type":"NSPrivacyCollectedDataTypeAdvertisingData","linked":false,"tracking":true,"purposes":["NSPrivacyCollectedDataTypePurposeThirdPartyAdvertising"]}],"requiredReasonApis":[{"category":"NSPrivacyAccessedAPICategoryUserDefaults","reasons":["CA92.1"]}]}'::jsonb,
 '{"collected":["DEVICE_OR_OTHER_IDS","APP_INTERACTIONS","DIAGNOSTICS"],"shared":["DEVICE_OR_OTHER_IDS"],"purposes":["ADVERTISING_OR_MARKETING","FRAUD_PREVENTION"]}'::jsonb,
 '["v9wttpbfk9.skadnetwork","n38lu8286q.skadnetwork"]'::jsonb,
 'https://developers.facebook.com/docs/audience-network/',
 'https://developers.facebook.com/docs/audience-network/',
 'https://github.com/facebook/facebook-ios-sdk',
 '2026-11-29 00:00:00.000000+08:00', 50),

-- 6. Firebase Analytics
(2201000000000000006, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'firebase_analytics', 'Firebase Analytics', 'ANALYTICS',
 '{"iosFrameworks":["FirebaseAnalytics","FirebaseCore"],"iosPodsOrSpm":["FirebaseAnalytics","firebase-ios-sdk"],"androidMetaInfPrefixes":["com.google.firebase_firebase-analytics"],"androidManifestPrefixes":["com.google.firebase.analytics."],"flutterPubPackages":["firebase_analytics"],"npmPackages":["@react-native-firebase/analytics"]}'::jsonb,
 '{"ios":"10.22.0","android":"21.6.0"}'::jsonb,
 null,
 '{"collectedDataTypes":[{"type":"NSPrivacyCollectedDataTypeProductInteraction","linked":false,"tracking":false,"purposes":["NSPrivacyCollectedDataTypePurposeAnalytics"]},{"type":"NSPrivacyCollectedDataTypeDeviceID","linked":false,"tracking":false,"purposes":["NSPrivacyCollectedDataTypePurposeAnalytics"]}],"requiredReasonApis":[{"category":"NSPrivacyAccessedAPICategoryUserDefaults","reasons":["CA92.1"]}]}'::jsonb,
 '{"collected":["DEVICE_OR_OTHER_IDS","APP_INTERACTIONS","DIAGNOSTICS"],"shared":[],"purposes":["ANALYTICS","APP_FUNCTIONALITY"]}'::jsonb,
 '[]'::jsonb,
 'https://firebase.google.com/docs/ios/app-store-data-collection',
 'https://firebase.google.com/docs/android/play-data-disclosure',
 'https://github.com/firebase/firebase-ios-sdk',
 '2026-11-29 00:00:00.000000+08:00', 60),

-- 7. Firebase Crashlytics
(2201000000000000007, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'firebase_crashlytics', 'Firebase Crashlytics', 'CRASH',
 '{"iosFrameworks":["FirebaseCrashlytics"],"iosPodsOrSpm":["FirebaseCrashlytics"],"androidMetaInfPrefixes":["com.google.firebase_firebase-crashlytics"],"androidManifestPrefixes":["com.google.firebase.crashlytics."],"flutterPubPackages":["firebase_crashlytics"],"npmPackages":["@react-native-firebase/crashlytics"]}'::jsonb,
 '{"ios":"10.22.0","android":"18.6.0"}'::jsonb,
 null,
 '{"collectedDataTypes":[{"type":"NSPrivacyCollectedDataTypeCrashData","linked":false,"tracking":false,"purposes":["NSPrivacyCollectedDataTypePurposeAppFunctionality"]}],"requiredReasonApis":[{"category":"NSPrivacyAccessedAPICategoryFileTimestamp","reasons":["C617.1"]},{"category":"NSPrivacyAccessedAPICategoryDiskSpace","reasons":["E174.1"]}]}'::jsonb,
 '{"collected":["CRASH_LOGS","DIAGNOSTICS","DEVICE_OR_OTHER_IDS"],"shared":[],"purposes":["ANALYTICS","APP_FUNCTIONALITY"]}'::jsonb,
 '[]'::jsonb,
 'https://firebase.google.com/docs/ios/app-store-data-collection',
 'https://firebase.google.com/docs/android/play-data-disclosure',
 'https://github.com/firebase/firebase-ios-sdk',
 '2026-11-29 00:00:00.000000+08:00', 70),

-- 8. Sentry
(2201000000000000008, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'sentry_sdk', 'Sentry Mobile SDK', 'CRASH',
 '{"iosFrameworks":["Sentry"],"iosPodsOrSpm":["Sentry","sentry-cocoa"],"androidMetaInfPrefixes":["io.sentry_sentry-android"],"androidManifestPrefixes":["io.sentry.android."],"flutterPubPackages":["sentry_flutter"],"npmPackages":["@sentry/react-native"]}'::jsonb,
 '{"ios":"8.21.0","android":"7.6.0"}'::jsonb,
 null,
 '{"collectedDataTypes":[{"type":"NSPrivacyCollectedDataTypeCrashData","linked":false,"tracking":false,"purposes":["NSPrivacyCollectedDataTypePurposeAppFunctionality"]},{"type":"NSPrivacyCollectedDataTypePerformanceData","linked":false,"tracking":false,"purposes":["NSPrivacyCollectedDataTypePurposeAppFunctionality"]}],"requiredReasonApis":[{"category":"NSPrivacyAccessedAPICategoryFileTimestamp","reasons":["C617.1"]},{"category":"NSPrivacyAccessedAPICategorySystemBootTime","reasons":["35F9.1"]}]}'::jsonb,
 '{"collected":["CRASH_LOGS","DIAGNOSTICS"],"shared":[],"purposes":["APP_FUNCTIONALITY","ANALYTICS"]}'::jsonb,
 '[]'::jsonb,
 'https://docs.sentry.io/platforms/apple/data-management/apple-privacy-manifest/',
 'https://docs.sentry.io/platforms/android/data-management/',
 'https://github.com/getsentry/sentry-cocoa',
 '2026-11-29 00:00:00.000000+08:00', 80),

-- 9. RevenueCat (Official IAP Wrapper)
(2201000000000000009, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'revenuecat_sdk', 'RevenueCat Purchases SDK', 'OFFICIAL_IAP',
 '{"iosFrameworks":["RevenueCat"],"iosPodsOrSpm":["RevenueCat","purchases-ios"],"androidMetaInfPrefixes":["com.revenuecat.purchases_purchases"],"androidManifestPrefixes":["com.revenuecat.purchases."],"flutterPubPackages":["purchases_flutter"],"npmPackages":["react-native-purchases"]}'::jsonb,
 '{"ios":"4.36.0","android":"7.7.0"}'::jsonb,
 null,
 '{"collectedDataTypes":[{"type":"NSPrivacyCollectedDataTypePurchaseHistory","linked":true,"tracking":false,"purposes":["NSPrivacyCollectedDataTypePurposeAppFunctionality","NSPrivacyCollectedDataTypePurposeAnalytics"]},{"type":"NSPrivacyCollectedDataTypeUserID","linked":true,"tracking":false,"purposes":["NSPrivacyCollectedDataTypePurposeAppFunctionality"]}],"requiredReasonApis":[{"category":"NSPrivacyAccessedAPICategoryUserDefaults","reasons":["CA92.1"]}]}'::jsonb,
 '{"collected":["PURCHASE_HISTORY","USER_IDS"],"shared":[],"purposes":["APP_FUNCTIONALITY","ANALYTICS"]}'::jsonb,
 '[]'::jsonb,
 'https://www.revenuecat.com/docs/apple-app-privacy',
 'https://www.revenuecat.com/docs/google-plays-data-safety',
 'https://github.com/RevenueCat/purchases-ios',
 '2026-11-29 00:00:00.000000+08:00', 90),

-- 10. Stripe (Third-Party Payment)
(2201000000000000010, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'stripe_sdk', 'Stripe Mobile SDK', 'THIRD_PARTY_PAYMENT',
 '{"iosFrameworks":["Stripe","StripeCore","StripePaymentSheet"],"iosPodsOrSpm":["Stripe","StripePaymentSheet","stripe-ios"],"androidMetaInfPrefixes":["com.stripe_paymentsheet","com.stripe_stripe-android"],"androidManifestPrefixes":["com.stripe.android."],"flutterPubPackages":["flutter_stripe"],"npmPackages":["@stripe/stripe-react-native"]}'::jsonb,
 '{"ios":"23.25.0","android":"20.40.0"}'::jsonb,
 null,
 '{"collectedDataTypes":[{"type":"NSPrivacyCollectedDataTypePaymentInfo","linked":true,"tracking":false,"purposes":["NSPrivacyCollectedDataTypePurposeAppFunctionality"]}],"requiredReasonApis":[{"category":"NSPrivacyAccessedAPICategoryUserDefaults","reasons":["CA92.1"]}]}'::jsonb,
 '{"collected":["USER_PAYMENT_INFO","DIAGNOSTICS"],"shared":[],"purposes":["APP_FUNCTIONALITY","FRAUD_PREVENTION"]}'::jsonb,
 '[]'::jsonb,
 'https://docs.stripe.com/payments/accept-a-payment?platform=ios',
 'https://docs.stripe.com/payments/accept-a-payment?platform=android',
 'https://github.com/stripe/stripe-ios',
 '2026-11-29 00:00:00.000000+08:00', 100),

-- 11. PayPal / Braintree (Third-Party Payment)
(2201000000000000011, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'paypal_sdk', 'PayPal / Braintree Mobile SDK', 'THIRD_PARTY_PAYMENT',
 '{"iosFrameworks":["BraintreeCore","PayPalCheckout"],"iosPodsOrSpm":["Braintree","PayPalCheckout","braintree_ios"],"androidMetaInfPrefixes":["com.braintreepayments.api_braintree-core","com.paypal.android_"],"androidManifestPrefixes":["com.braintreepayments.api.","com.paypal.android."],"flutterPubPackages":["flutter_braintree"],"npmPackages":["react-native-paypal"]}'::jsonb,
 '{"ios":"6.16.0","android":"4.45.0"}'::jsonb,
 null,
 '{"collectedDataTypes":[{"type":"NSPrivacyCollectedDataTypePaymentInfo","linked":true,"tracking":false,"purposes":["NSPrivacyCollectedDataTypePurposeAppFunctionality"]}],"requiredReasonApis":[{"category":"NSPrivacyAccessedAPICategoryUserDefaults","reasons":["CA92.1"]}]}'::jsonb,
 '{"collected":["USER_PAYMENT_INFO","DEVICE_OR_OTHER_IDS"],"shared":[],"purposes":["APP_FUNCTIONALITY","FRAUD_PREVENTION"]}'::jsonb,
 '[]'::jsonb,
 'https://developer.paypal.com/braintree/docs/guides/client-sdk/setup/ios/v6',
 'https://developer.paypal.com/braintree/docs/guides/client-sdk/setup/android/v4',
 'https://github.com/braintree/braintree_ios',
 '2026-11-29 00:00:00.000000+08:00', 110),

-- 12. Facebook Login & App Events
(2201000000000000012, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'facebook_login', 'Meta Facebook SDK (Login & App Events)', 'SOCIAL_LOGIN',
 '{"iosFrameworks":["FBSDKCoreKit","FBSDKLoginKit"],"iosPodsOrSpm":["FBSDKCoreKit","FBSDKLoginKit","facebook-ios-sdk"],"androidMetaInfPrefixes":["com.facebook.android_facebook-login","com.facebook.android_facebook-core"],"androidManifestPrefixes":["com.facebook.FacebookActivity","com.facebook.login."],"flutterPubPackages":["flutter_facebook_auth"],"npmPackages":["react-native-fbsdk-next"]}'::jsonb,
 '{"ios":"17.0.0","android":"17.0.0"}'::jsonb,
 null,
 '{"collectedDataTypes":[{"type":"NSPrivacyCollectedDataTypeUserID","linked":true,"tracking":false,"purposes":["NSPrivacyCollectedDataTypePurposeAppFunctionality"]},{"type":"NSPrivacyCollectedDataTypeDeviceID","linked":false,"tracking":true,"purposes":["NSPrivacyCollectedDataTypePurposeThirdPartyAdvertising"]}],"requiredReasonApis":[{"category":"NSPrivacyAccessedAPICategoryUserDefaults","reasons":["CA92.1"]}]}'::jsonb,
 '{"collected":["NAME","EMAIL_ADDRESS","USER_IDS","DEVICE_OR_OTHER_IDS"],"shared":["DEVICE_OR_OTHER_IDS"],"purposes":["ACCOUNT_MANAGEMENT","ADVERTISING_OR_MARKETING"]}'::jsonb,
 '["v9wttpbfk9.skadnetwork","n38lu8286q.skadnetwork"]'::jsonb,
 'https://developers.facebook.com/docs/ios/getting-started/',
 'https://developers.facebook.com/docs/android/getting-started/',
 'https://github.com/facebook/facebook-ios-sdk',
 '2026-11-29 00:00:00.000000+08:00', 120),

-- 13. Google Sign-In
(2201000000000000013, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'google_signin', 'Google Sign-In', 'SOCIAL_LOGIN',
 '{"iosFrameworks":["GoogleSignIn"],"iosPodsOrSpm":["GoogleSignIn","GoogleSignIn-iOS"],"androidMetaInfPrefixes":["com.google.android.gms_play-services-auth"],"androidManifestPrefixes":["com.google.android.gms.auth.api.signin."],"flutterPubPackages":["google_sign_in"],"npmPackages":["@react-native-google-signin/google-signin"]}'::jsonb,
 '{"ios":"7.1.0","android":"21.0.0"}'::jsonb,
 null,
 '{"collectedDataTypes":[{"type":"NSPrivacyCollectedDataTypeEmailAddress","linked":true,"tracking":false,"purposes":["NSPrivacyCollectedDataTypePurposeAppFunctionality"]},{"type":"NSPrivacyCollectedDataTypeName","linked":true,"tracking":false,"purposes":["NSPrivacyCollectedDataTypePurposeAppFunctionality"]}],"requiredReasonApis":[]}'::jsonb,
 '{"collected":["NAME","EMAIL_ADDRESS","USER_IDS"],"shared":[],"purposes":["ACCOUNT_MANAGEMENT","APP_FUNCTIONALITY"]}'::jsonb,
 '[]'::jsonb,
 'https://developers.google.com/identity/sign-in/ios',
 'https://developers.google.com/identity/sign-in/android',
 'https://github.com/google/GoogleSignIn-iOS',
 '2026-11-29 00:00:00.000000+08:00', 130),

-- 14. AppsFlyer (MMP)
(2201000000000000014, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'appsflyer_sdk', 'AppsFlyer Attribution SDK', 'MMP',
 '{"iosFrameworks":["AppsFlyerLib"],"iosPodsOrSpm":["AppsFlyerFramework"],"androidMetaInfPrefixes":["com.appsflyer_af-android-sdk"],"androidManifestPrefixes":["com.appsflyer."],"flutterPubPackages":["appsflyer_sdk"],"npmPackages":["react-native-appsflyer"]}'::jsonb,
 '{"ios":"6.14.0","android":"6.14.0"}'::jsonb,
 null,
 '{"collectedDataTypes":[{"type":"NSPrivacyCollectedDataTypeDeviceID","linked":false,"tracking":true,"purposes":["NSPrivacyCollectedDataTypePurposeAnalytics","NSPrivacyCollectedDataTypePurposeThirdPartyAdvertising"]}],"requiredReasonApis":[{"category":"NSPrivacyAccessedAPICategoryUserDefaults","reasons":["CA92.1"]},{"category":"NSPrivacyAccessedAPICategorySystemBootTime","reasons":["35F9.1"]}]}'::jsonb,
 '{"collected":["DEVICE_OR_OTHER_IDS","APP_INTERACTIONS","DIAGNOSTICS"],"shared":["DEVICE_OR_OTHER_IDS"],"purposes":["ANALYTICS","ADVERTISING_OR_MARKETING","FRAUD_PREVENTION"]}'::jsonb,
 '[]'::jsonb,
 'https://dev.appsflyer.com/hc/docs/ios-sdk',
 'https://dev.appsflyer.com/hc/docs/android-sdk',
 'https://github.com/AppsFlyerSDK/AppsFlyerFramework',
 '2026-11-29 00:00:00.000000+08:00', 140),

-- 15. Adjust (MMP)
(2201000000000000015, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'adjust_sdk', 'Adjust Attribution SDK', 'MMP',
 '{"iosFrameworks":["AdjustSdk"],"iosPodsOrSpm":["Adjust","ios_sdk"],"androidMetaInfPrefixes":["com.adjust.sdk_adjust-android"],"androidManifestPrefixes":["com.adjust.sdk."],"flutterPubPackages":["adjust_sdk"],"npmPackages":["react-native-adjust"]}'::jsonb,
 '{"ios":"4.38.0","android":"4.38.0"}'::jsonb,
 null,
 '{"collectedDataTypes":[{"type":"NSPrivacyCollectedDataTypeDeviceID","linked":false,"tracking":true,"purposes":["NSPrivacyCollectedDataTypePurposeAnalytics","NSPrivacyCollectedDataTypePurposeThirdPartyAdvertising"]}],"requiredReasonApis":[{"category":"NSPrivacyAccessedAPICategoryUserDefaults","reasons":["CA92.1"]}]}'::jsonb,
 '{"collected":["DEVICE_OR_OTHER_IDS","APP_INTERACTIONS"],"shared":["DEVICE_OR_OTHER_IDS"],"purposes":["ANALYTICS","ADVERTISING_OR_MARKETING"]}'::jsonb,
 '[]'::jsonb,
 'https://dev.adjust.com/en/sdk/ios/',
 'https://help.adjust.com/en/article/google-play-data-safety',
 'https://github.com/adjust/ios_sdk',
 '2026-11-29 00:00:00.000000+08:00', 150);

/*==============================================================*/
/* 3. 首批 14 条覆盖 4 大支柱的 P0 硬校验规则                     */
/*==============================================================*/
insert into compliance_rule_definition (id, create_time, create_by, update_time, update_by, data_status, del_flag, version,
                                        rule_code, seo_slug, pillar, platform, severity, guideline_ref,
                                        evaluator_type, condition_json, target_markets_json, is_free_preview, sort)
values
-- STORE_READINESS
(2202000000000000001, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'STORE_IOS_PRIVACY_MANIFEST_MISSING', 'apple-privacyinfo-xcprivacy-missing', 'STORE_READINESS', 'ios', 'BLOCKER',
 'App Store Connect ITMS-91053 / Privacy Manifest', 'MISSING_MANIFEST_KEY',
 '{"checkField":"hasPrivacyManifest","expectedBoolean":true}'::jsonb, '["GLOBAL"]'::jsonb, true, 10),

(2202000000000000002, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'STORE_ANDROID_TARGET_SDK_LOW', 'google-play-target-sdk-version-requirement', 'STORE_READINESS', 'android', 'BLOCKER',
 'Google Play Target API Level Requirement', 'MIN_TARGET_SDK',
 '{"minTargetSdk":35}'::jsonb, '["GLOBAL"]'::jsonb, true, 20),

(2202000000000000003, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'AUTH_APPLE_48_SIWA_REQUIRED', 'apple-guideline-4-8-sign-in-with-apple', 'STORE_READINESS', 'ios', 'BLOCKER',
 'App Store Review Guideline 4.8', 'MISSING_ENTITLEMENT',
 '{"hasSdkCategory":"SOCIAL_LOGIN","requiredEntitlement":"com.apple.developer.applesignin"}'::jsonb, '["GLOBAL"]'::jsonb, false, 30),

(2202000000000000004, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'STORE_IOS_ENCRYPTION_FLAG_MISSING', 'ios-itsappusesnonexemptencryption-missing', 'STORE_READINESS', 'ios', 'WARNING',
 'App Store Export Compliance', 'MISSING_MANIFEST_KEY',
 '{"requiredPlistKeys":["ITSAppUsesNonExemptEncryption"]}'::jsonb, '["GLOBAL"]'::jsonb, false, 40),

-- PRIVACY_LAW
(2202000000000000005, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'PRIVACY_ACCOUNT_DELETION_MISSING', 'app-store-google-play-account-deletion-requirement', 'PRIVACY_LAW', 'both', 'BLOCKER',
 'App Store Guideline 5.1.1(v) & Google Play Account Deletion Policy', 'BOOLEAN_CONFIG_CONFLICT',
 '{"whenQuestionnaireTrue":"supportsAccountCreation","requireQuestionnaireTrue":"hasAccountDeletionFlow"}'::jsonb, '["GLOBAL"]'::jsonb, false, 50),

(2202000000000000006, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'PRIVACY_EEA_DSA_TRADER_REQUIRED', 'eu-dsa-trader-status-app-store-google-play', 'PRIVACY_LAW', 'both', 'WARNING',
 'EU Digital Services Act (DSA) Articles 30-31', 'BOOLEAN_CONFIG_CONFLICT',
 '{"whenQuestionnaireTrue":"hasMonetization","requireQuestionnaireTrue":"hasDsaTraderVerified"}'::jsonb, '["EEA"]'::jsonb, false, 60),

(2202000000000000007, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'PRIVACY_FB_AUTOLOG_EEA_CONFLICT', 'facebook-sdk-gdpr-autolog-eea-compliance', 'PRIVACY_LAW', 'both', 'WARNING',
 'GDPR & Meta Platform Terms', 'BOOLEAN_CONFIG_CONFLICT',
 '{"hasSdkCode":"facebook_login","forbiddenTrueConfigKey":"facebookAutoLogAppEventsEnabled"}'::jsonb, '["EEA","UK"]'::jsonb, false, 70),

-- PAYMENT
(2202000000000000008, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'PAY_APPLE_311_CONFLICT', 'apple-guideline-3-1-1-stripe-third-party-payment', 'PAYMENT', 'ios', 'BLOCKER',
 'App Store Review Guideline 3.1.1', 'SDK_CONFLICT',
 '{"hasSdkCategory":"THIRD_PARTY_PAYMENT","businessGoodsType":"DIGITAL_GOODS","unlessHasEntitlement":"com.apple.developer.storekit.external-purchase"}'::jsonb, '["GLOBAL"]'::jsonb, false, 80),

(2202000000000000009, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'PAY_GOOGLE_DIGITAL_GOODS_CONFLICT', 'google-play-payments-policy-stripe-conflict', 'PAYMENT', 'android', 'BLOCKER',
 'Google Play Payments Policy', 'SDK_CONFLICT',
 '{"hasSdkCategory":"THIRD_PARTY_PAYMENT","businessGoodsType":"DIGITAL_GOODS"}'::jsonb, '["GLOBAL"]'::jsonb, false, 90),

-- AD_SAFETY
(2202000000000000010, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'AD_EEA_CONSENT_MODE_V2_MISSING', 'admob-firebase-google-consent-mode-v2-eea', 'AD_SAFETY', 'both', 'BLOCKER',
 'Google EU User Consent Policy (Consent Mode v2 & Certified CMP)', 'MISSING_MANIFEST_KEY',
 '{"whenHasAnySdk":["google_admob","firebase_analytics"],"requireConsentModeV2Keys":true,"requireAnySdkCategory":"CMP"}'::jsonb, '["EEA","UK"]'::jsonb, false, 100),

(2202000000000000011, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'AD_APP_ADS_TXT_CROSS_CHECK', 'admob-applovin-unity-app-ads-txt-checker', 'AD_SAFETY', 'both', 'WARNING',
 'IAB app-ads.txt Specification & Ad Network Policies', 'APP_ADS_TXT_CROSS_CHECK',
 '{"hasSdkCategory":"AD_NETWORK","checkRobotsTxtBlock":true}'::jsonb, '["GLOBAL"]'::jsonb, false, 110),

(2202000000000000012, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'AD_IOS_ATT_AND_SKAN_MISSING', 'ios-att-skadnetworkitems-admob-compliance', 'AD_SAFETY', 'ios', 'WARNING',
 'Apple App Tracking Transparency (ATT) & SKAdNetwork', 'MISSING_SKADNETWORK',
 '{"hasSdkCategory":"AD_NETWORK","requirePlistKey":"NSUserTrackingUsageDescription"}'::jsonb, '["GLOBAL"]'::jsonb, false, 120),

(2202000000000000013, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'AD_TEST_APP_ID_IN_PROD', 'admob-test-app-id-production-build', 'AD_SAFETY', 'both', 'BLOCKER',
 'Google AdMob Implementation Policy', 'BOOLEAN_CONFIG_CONFLICT',
 '{"forbiddenAdMobAppIdPrefix":"ca-app-pub-3940256099942544~"}'::jsonb, '["GLOBAL"]'::jsonb, true, 130),

(2202000000000000014, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'AD_COPPA_META_CONFLICT', 'coppa-children-app-meta-audience-network', 'AD_SAFETY', 'both', 'BLOCKER',
 'COPPA / Google Families Policy & Meta Audience Network Terms', 'SDK_CONFLICT',
 '{"hasSdkCode":"meta_audience_network","whenQuestionnaireTrue":"targetsChildrenUnder13"}'::jsonb, '["GLOBAL"]'::jsonb, false, 140);

/*==============================================================*/
/* 4. 首批 14 条规则的 en / zh 双语修复指南                       */
/*==============================================================*/
insert into compliance_rule_i18n (id, create_time, create_by, update_time, update_by, data_status, del_flag, version,
                                  rule_id, locale, title, summary, remediation_steps_md, appeal_hint)
values
-- Rule 1
(2203000000000000001, current_timestamp, 1, current_timestamp, 1, 1, 0, 0, 2202000000000000001, 'en',
 'Missing PrivacyInfo.xcprivacy manifest file',
 'Apple rejects builds (ITMS-91053) when required-reason APIs or commonly used SDKs lack a valid PrivacyInfo.xcprivacy file.',
 '1. Download the auto-generated `PrivacyInfo.xcprivacy` from the Artifacts tab.\n2. Drag it into your main Xcode app target and ensure **Target Membership** is checked.\n3. Verify via `Product > Archive > Distribute App > Privacy Report`.',
 'Confirm in App Review notes that PrivacyInfo.xcprivacy has been bundled in the main app target.'),
(2203000000000000002, current_timestamp, 1, current_timestamp, 1, 1, 0, 0, 2202000000000000001, 'zh',
 '缺少 Apple PrivacyInfo.xcprivacy 隐私清单文件',
 '未提供有效的 PrivacyInfo.xcprivacy 文件会导致上传 App Store Connect 时触发 ITMS-91053 自动打回。',
 '1. 在本报告交付物中一键下载自动合并生成的 `PrivacyInfo.xcprivacy`。\n2. 拖入 Xcode 主工程并勾选 **Target Membership**。\n3. 通过 `Product > Archive > Distribute App > Privacy Report` 核验无告警。',
 '在审核备注中说明主工程已正确打包 PrivacyInfo.xcprivacy。'),

-- Rule 2
(2203000000000000003, current_timestamp, 1, current_timestamp, 1, 1, 0, 0, 2202000000000000002, 'en',
 'Android targetSdkVersion ({{currentSdk}}) is below Google Play minimum ({{minTargetSdk}})',
 'Google Play blocks new app submissions and updates targeting an outdated Android API level.',
 'Update `targetSdk` to **{{minTargetSdk}}** or higher in `android/app/build.gradle`:\n```gradle\nandroid {\n  defaultConfig {\n    targetSdk {{minTargetSdk}}\n  }\n}\n```',
 null),
(2203000000000000004, current_timestamp, 1, current_timestamp, 1, 1, 0, 0, 2202000000000000002, 'zh',
 'Android targetSdkVersion ({{currentSdk}}) 低于 Google Play 最低要求 ({{minTargetSdk}})',
 'Google Play 会直接拦截低于当前强制 API 级别的新应用提交与版本更新。',
 '在 `android/app/build.gradle` 中将 `targetSdk` 升级至 **{{minTargetSdk}}** 及以上：\n```gradle\nandroid {\n  defaultConfig {\n    targetSdk {{minTargetSdk}}\n  }\n}\n```',
 null),

-- Rule 3
(2203000000000000005, current_timestamp, 1, current_timestamp, 1, 1, 0, 0, 2202000000000000003, 'en',
 'Third-party login detected without Sign in with Apple (Guideline 4.8)',
 'Apps offering social login ({{detectedSdks}}) on iOS must also offer Sign in with Apple with equivalent prominence.',
 '1. In Xcode, open **Signing & Capabilities** and add **Sign in with Apple** (`com.apple.developer.applesignin`).\n2. Place the native Sign in with Apple button alongside your existing social login options.',
 'Explain that Sign in with Apple has been added on the login screen with equal visual prominence.'),
(2203000000000000006, current_timestamp, 1, current_timestamp, 1, 1, 0, 0, 2202000000000000003, 'zh',
 '检测到第三方登录但未配置 Sign in with Apple（条款 4.8 必拒）',
 '在 iOS 端提供了第三方社交登录（{{detectedSdks}}）时，苹果强制要求同时提供同等显著位置的 Sign in with Apple。',
 '1. 在 Xcode **Signing & Capabilities** 中添加 **Sign in with Apple** 权限（`com.apple.developer.applesignin`）。\n2. 在登录页与其他第三方登录按钮同等显著地展示苹果登录按钮。',
 '在申诉中说明已按 4.8 要求在登录页补充同等展示位置的 Sign in with Apple。'),

-- Rule 4
(2203000000000000007, current_timestamp, 1, current_timestamp, 1, 1, 0, 0, 2202000000000000004, 'en',
 'Missing ITSAppUsesNonExemptEncryption key in Info.plist',
 'Omitting this key forces manual Export Compliance prompts on every TestFlight and App Store upload.',
 'If your app only uses standard HTTPS/TLS encryption, add the following to `Info.plist`:\n```xml\n<key>ITSAppUsesNonExemptEncryption</key>\n<false/>\n```',
 null),
(2203000000000000008, current_timestamp, 1, current_timestamp, 1, 1, 0, 0, 2202000000000000004, 'zh',
 'Info.plist 缺少出口加密声明 ITSAppUsesNonExemptEncryption',
 '未声明该键会导致每次上传 TestFlight 与提审都被手动卡在出口合规问卷。',
 '若应用仅使用标准 HTTPS/TLS 加密，在 `Info.plist` 中添加：\n```xml\n<key>ITSAppUsesNonExemptEncryption</key>\n<false/>\n```',
 null),

-- Rule 5
(2203000000000000009, current_timestamp, 1, current_timestamp, 1, 1, 0, 0, 2202000000000000005, 'en',
 'Account creation enabled without verified account deletion flow',
 'Both Apple (5.1.1(v)) and Google Play mandate an in-app account deletion option plus a public web deletion URL.',
 '1. Add a **Delete Account** button inside your app Settings screen (cannot rely solely on emailing support).\n2. Publish a public web URL where users can request account deletion and paste it into Google Play Data Safety.',
 'Include exact navigation steps to the in-app Delete Account button in Notes for Reviewer.'),
(2203000000000000010, current_timestamp, 1, current_timestamp, 1, 1, 0, 0, 2202000000000000005, 'zh',
 '支持账号注册但缺少合规的账号删除入口',
 'Apple（5.1.1(v)）与 Google Play 均强制要求提供应用内自助删除账号功能以及公开网页端删号链接。',
 '1. 在应用内“设置”页面提供可直接触发的 **删除账号** 入口（不能只留客服邮箱）。\n2. 提供公开的网页端账号删除申请链接并填入 Google Play Data Safety 表单。',
 '在审核备注中写明应用内删除账号的具体页面路径。'),

-- Rule 6
(2203000000000000011, current_timestamp, 1, current_timestamp, 1, 1, 0, 0, 2202000000000000006, 'en',
 'EU Digital Services Act (DSA) Trader Status verification required',
 'Monetized apps (paid, IAP, or ads) distributed in the EU must declare and verify Trader Status in App Store Connect and Play Console.',
 '1. Complete Trader verification under **App Store Connect > Business > Compliance > Digital Services Act**.\n2. To avoid exposing your home address, consider using a verified business/registered mailing address.',
 null),
(2203000000000000012, current_timestamp, 1, current_timestamp, 1, 1, 0, 0, 2202000000000000006, 'zh',
 '面向欧盟发行的变现应用需完成 EU DSA 交易者身份核验',
 '在欧盟上架且含任何变现（付费/内购/广告）的应用，必须在双商店后台完成 DSA Trader Status 核验，否则将在欧盟区下架。',
 '1. 在 **App Store Connect > 商务 > 合规性 > 数字服务法案** 及 Google Play 后台提交交易者信息。\n2. 如不愿公开个人家庭住址，建议提前准备合规商业通信地址或公司主体。',
 null),

-- Rule 7
(2203000000000000013, current_timestamp, 1, current_timestamp, 1, 1, 0, 0, 2202000000000000007, 'en',
 'Facebook SDK auto-logging enabled before GDPR consent in EEA/UK',
 'Automatically logging App Events or collecting Advertiser ID before user consent violates GDPR and Meta Platform Terms.',
 'Set `FacebookAutoLogAppEventsEnabled` and `FacebookAdvertiserIDCollectionEnabled` to `false` in `Info.plist` / `AndroidManifest.xml`, and enable them programmatically only after CMP consent is granted.',
 null),
(2203000000000000014, current_timestamp, 1, current_timestamp, 1, 1, 0, 0, 2202000000000000007, 'zh',
 '欧盟/英国地区 Facebook SDK 未延迟自动事件上报（违反 GDPR）',
 '在用户同意 GDPR 弹窗前自动上报 App Events 或采集广告 ID，极易触发合规风险与 Meta 平台警告。',
 '在 `Info.plist` / `AndroidManifest.xml` 中将 `FacebookAutoLogAppEventsEnabled` 与 `FacebookAdvertiserIDCollectionEnabled` 默认设为 `false`，待用户同意 CMP 后再代码开启。',
 null),

-- Rule 8
(2203000000000000015, current_timestamp, 1, current_timestamp, 1, 1, 0, 0, 2202000000000000008, 'en',
 'Third-party payment SDK ({{detectedSdks}}) used for digital goods on iOS (Guideline 3.1.1)',
 'Digital subscriptions, credits, or unlocked features on iOS must use Apple StoreKit In-App Purchase unless approved under regional external purchase entitlements.',
 '1. Route all digital goods through **StoreKit / RevenueCat**.\n2. Remove third-party payment SDKs from digital checkout flows, OR apply for Apple External Purchase Entitlement (`com.apple.developer.storekit.external-purchase`) for eligible US/EU storefronts.',
 'If third-party payment is strictly for physical goods or offline services, clarify this explicitly in App Review notes with screenshots.'),
(2203000000000000016, current_timestamp, 1, current_timestamp, 1, 1, 0, 0, 2202000000000000008, 'zh',
 'iOS 数字商品检测到第三方支付 SDK（{{detectedSdks}}），触发条款 3.1.1 必拒',
 'iOS 端售卖数字会员、AI 额度或解锁功能必须走 Apple StoreKit 内购，直接走第三方支付几乎 100% 拒审甚至封号。',
 '1. 将全部数字商品切换为 **StoreKit / RevenueCat** 内购。\n2. 若确需在美区/欧区使用外链支付，必须先申请并配置 `com.apple.developer.storekit.external-purchase` Entitlement。',
 '如第三方支付仅用于实物电商或线下服务，请在审核备注中明确说明并附带实物商品截图。'),

-- Rule 9
(2203000000000000017, current_timestamp, 1, current_timestamp, 1, 1, 0, 0, 2202000000000000009, 'en',
 'Third-party payment SDK ({{detectedSdks}}) used for digital goods on Google Play',
 'Google Play Payments Policy requires Google Play Billing for in-app digital goods and subscriptions.',
 'Integrate **Google Play Billing Library** (or RevenueCat) for all digital goods, or enroll in Google Play User Choice Billing where eligible.',
 'Clarify in Play Console notes if third-party checkout is exclusively used for physical goods or real-world services.'),
(2203000000000000018, current_timestamp, 1, current_timestamp, 1, 1, 0, 0, 2202000000000000009, 'zh',
 'Google Play 数字商品检测到第三方支付 SDK（{{detectedSdks}}）',
 'Google Play 支付政策强制要求应用内数字虚拟商品与订阅接入 Google Play Billing。',
 '请将数字商品结账接入 **Google Play Billing**（或 RevenueCat），或在适用地区申请官方 User Choice Billing 计划。',
 '若仅用于实物商品或线下服务，请在提交说明中明确备注。'),

-- Rule 10
(2203000000000000019, current_timestamp, 1, current_timestamp, 1, 1, 0, 0, 2202000000000000010, 'en',
 'Missing Google Consent Mode v2 default keys or certified CMP for EEA/UK',
 'Serving AdMob ads or Firebase Analytics in EEA/UK without a certified CMP (Google UMP >= 3.0.0) and Consent Mode v2 signals causes zero ad fill or policy warnings.',
 '1. Integrate **Google UMP SDK** and call `requestConsentInfoUpdate` before initializing Mobile Ads.\n2. Declare the 4 default consent keys (`ad_storage`, `analytics_storage`, `ad_user_data`, `ad_personalization`) in `AndroidManifest.xml` / `Info.plist`.',
 null),
(2203000000000000020, current_timestamp, 1, current_timestamp, 1, 1, 0, 0, 2202000000000000010, 'zh',
 '欧盟/英国地区缺少 Google Consent Mode v2 默认键或认证 CMP',
 '面向欧洲投放 AdMob 或使用 Firebase Analytics 但未配置认证 CMP（如 Google UMP >= 3.0.0）与 Consent Mode v2 信号，会导致欧洲广告零填充或政策警告。',
 '1. 集成 **Google UMP SDK**，在初始化广告前完成同意状态校验。\n2. 在 `AndroidManifest.xml` / `Info.plist` 中补齐 4 个 Consent Mode v2 默认配置键（`ad_storage`、`analytics_storage`、`ad_user_data`、`ad_personalization`）。',
 null),

-- Rule 11
(2203000000000000021, current_timestamp, 1, current_timestamp, 1, 1, 0, 0, 2202000000000000011, 'en',
 'app-ads.txt missing authorized ad network entries or blocked by robots.txt',
 'Missing publisher entries for integrated ad networks ({{missingDomains}}) or blocking crawlers via robots.txt causes ad serving limits and low fill rates.',
 '1. Publish `https://{{domain}}/app-ads.txt` containing valid seller lines for: **{{missingDomains}}**.\n2. Ensure `https://{{domain}}/robots.txt` does NOT disallow `/app-ads.txt`.',
 null),
(2203000000000000022, current_timestamp, 1, current_timestamp, 1, 1, 0, 0, 2202000000000000011, 'zh',
 'app-ads.txt 缺少已集成广告平台授权行或被 robots.txt 拦截',
 '官网根目录缺失已集成广告网络（{{missingDomains}}）的授权记录，或被 `robots.txt` 屏蔽爬虫，会直接导致 AdMob 审核卡住或广告填充率暴跌。',
 '1. 在 `https://{{domain}}/app-ads.txt` 中补齐 **{{missingDomains}}** 的官方授权行。\n2. 检查 `https://{{domain}}/robots.txt`，确保未禁止抓取 `/app-ads.txt`。',
 null),

-- Rule 12
(2203000000000000023, current_timestamp, 1, current_timestamp, 1, 1, 0, 0, 2202000000000000012, 'en',
 'Missing iOS ATT usage description or SKAdNetworkItems for integrated ad SDKs',
 'Monetizing with ad networks on iOS without ATT explanation and required SKAdNetwork IDs hurts eCPM and can trigger Guideline 5.1.2 rejections.',
 '1. Add a clear `NSUserTrackingUsageDescription` in `Info.plist`.\n2. Copy the missing `SKAdNetworkItems` XML snippet from the Artifacts tab into `Info.plist`.',
 null),
(2203000000000000024, current_timestamp, 1, current_timestamp, 1, 1, 0, 0, 2202000000000000012, 'zh',
 'iOS 广告变现缺少 ATT 权限说明或核心 SKAdNetworkItems',
 '集成广告 SDK 但漏配 ATT 文案或缺失官方 `SKAdNetworkIdentifier`，会导致 iOS 广告收益骤降或触发 5.1.2 拒审。',
 '1. 在 `Info.plist` 中补充清晰的 `NSUserTrackingUsageDescription` 文案。\n2. 从交付物页复制缺失的 `SKAdNetworkItems` XML 片段粘贴进 `Info.plist`。',
 null),

-- Rule 13
(2203000000000000025, current_timestamp, 1, current_timestamp, 1, 1, 0, 0, 2202000000000000013, 'en',
 'Google AdMob test App ID detected in release build',
 'Your build still contains Google sample test App ID (`ca-app-pub-3940256099942544~...`), which prevents live ad serving.',
 'Replace `GADApplicationIdentifier` (`Info.plist`) or `com.google.android.gms.ads.APPLICATION_ID` (`AndroidManifest.xml`) with your real AdMob App ID before release.',
 null),
(2203000000000000026, current_timestamp, 1, current_timestamp, 1, 1, 0, 0, 2202000000000000013, 'zh',
 '正式发版包中残留 Google AdMob 测试 App ID',
 '检测到测试用 App ID（`ca-app-pub-3940256099942544~...`），上线后将无法展示正式广告产生收益。',
 '发版前请将 `Info.plist` 中的 `GADApplicationIdentifier` 或 `AndroidManifest.xml` 中的 `com.google.android.gms.ads.APPLICATION_ID` 替换为正式 AdMob App ID。',
 null),

-- Rule 14
(2203000000000000027, current_timestamp, 1, current_timestamp, 1, 1, 0, 0, 2202000000000000014, 'en',
 'Meta Audience Network is prohibited in apps targeting children under 13 (COPPA)',
 'Meta Audience Network policy and Google Families Policy prohibit serving Meta behavioral ads to child-directed apps.',
 'Remove `FBAudienceNetwork` / `audience-network-sdk` from child-directed builds, and use only Google Play Families Self-Certified ad SDKs with child-directed flags enabled.',
 null),
(2203000000000000028, current_timestamp, 1, current_timestamp, 1, 1, 0, 0, 2202000000000000014, 'zh',
 '面向 13 岁以下儿童的应用禁止接入 Meta Audience Network（违反 COPPA）',
 'Meta Audience Network 与 Google 亲子政策均严禁在儿童定向应用中投放 Meta 个性化广告，极易导致直接下架或封号。',
 '请从儿童应用包中移除 Meta Audience Network SDK，仅选用 Google Play 亲子自认证广告 SDK 并开启儿童定向过滤标记。',
 null);

/*==============================================================*/
/* 5. 首批 10 个官方政策与 SDK 变更监控源                         */
/*==============================================================*/
insert into compliance_policy_source (id, create_time, create_by, update_time, update_by, data_status, del_flag, version,
                                      source_code, platform, source_type, source_url, last_content_hash, last_checked_at, last_changed_at)
values
(2204000000000000001, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'apple_review_guidelines', 'APPLE', 'OFFICIAL_HTML', 'https://developer.apple.com/app-store/review/guidelines/', null, null, null),
(2204000000000000002, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'apple_third_party_sdk_req', 'APPLE', 'OFFICIAL_HTML', 'https://developer.apple.com/support/third-party-sdk-requirements/', null, null, null),
(2204000000000000003, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'apple_required_reason_apis', 'APPLE', 'OFFICIAL_HTML', 'https://developer.apple.com/documentation/bundleresources/describing-use-of-required-reason-api', null, null, null),
(2204000000000000004, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'google_play_target_api', 'GOOGLE', 'OFFICIAL_HTML', 'https://developer.android.com/google/play/requirements/target-sdk', null, null, null),
(2204000000000000005, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'google_play_sdk_index', 'GOOGLE', 'PLAYWRIGHT_PAGE', 'https://developer.android.com/distribute/sdk-index', null, null, null),
(2204000000000000006, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'google_admob_eu_consent', 'ADMOB', 'OFFICIAL_HTML', 'https://developers.google.com/admob/android/privacy/gdpr', null, null, null),
(2204000000000000007, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'applovin_max_privacy', 'APPLOVIN', 'OFFICIAL_HTML', 'https://developers.applovin.com/en/ios/overview/privacy', null, null, null),
(2204000000000000008, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'unity_ads_privacy', 'UNITY', 'OFFICIAL_HTML', 'https://docs.unity.com/ads/en-us/manual/GDPRCompliance', null, null, null),
(2204000000000000009, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'meta_ios_sdk_releases', 'META', 'GITHUB_RAW', 'https://api.github.com/repos/facebook/facebook-ios-sdk/releases/latest', null, null, null),
(2204000000000000010, current_timestamp, 1, current_timestamp, 1, 1, 0, 0,
 'x_developer_policy', 'X', 'OFFICIAL_HTML', 'https://developer.x.com/en/developer-terms/policy', null, null, null);

commit;
