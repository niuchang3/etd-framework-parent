package org.etd.compliance.engine.core;

import java.sql.Connection;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.etd.compliance.engine.constant.CollectionStatus;
import org.etd.compliance.engine.constant.EvidenceCode;
import org.etd.compliance.engine.constant.EvidenceConfidence;
import org.etd.compliance.engine.constant.EvidenceScope;
import org.etd.compliance.engine.constant.EvidenceSource;
import org.etd.compliance.engine.controller.vo.DetectedSdkVO;
import org.etd.compliance.engine.model.AppleSdkList;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.model.ScanEvidence;
import org.etd.compliance.engine.model.ScanFacts;
import org.etd.compliance.engine.model.SdkCatalogModel;
import org.etd.compliance.engine.model.SdkKnowledge.VersionRule;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 通过实际初始化表核对产品、模块、指纹、依赖及版本边界。 */
class SdkKnowledgeTest {
    private static RuleEngineSnapshot snapshot;
    private final SdkFingerprintMatcher matcher = new SdkFingerprintMatcher();

    @BeforeAll
    static void loadCatalog() throws Exception {
        ComplianceSqlCatalogConsistencyTest database = new ComplianceSqlCatalogConsistencyTest();
        try (Connection connection = database.openH2WithComplianceSql()) {
            snapshot = database.buildSnapshotFromDatabase(connection);
        }
    }

    @Test
    void firebaseModulesDoNotImplyAnalyticsOrTransitivePresence() {
        for (String module : List.of("Core", "Auth", "Firestore", "Analytics", "Crashlytics", "Messaging")) {
            List<DetectedSdkVO> matches = detect("ios", "Firebase" + module);
            Assertions.assertEquals(1, matches.size());
            DetectedSdkVO sdk = matches.getFirst();
            Assertions.assertEquals("Firebase", sdk.getProductName());
            Assertions.assertEquals("firebase_" + module.toLowerCase(Locale.ROOT), sdk.getSdkCode());
            Assertions.assertEquals("Firebase" + module, sdk.getIdentifier());
        }
        SdkCatalogModel auth = snapshot.getSdkByCode().get("firebase_auth");
        Assertions.assertEquals("firebase_core", auth.getDependencies().getFirst().targetCode());
        Assertions.assertTrue(detect("ios", "firebase-ios-sdk").isEmpty());
        Assertions.assertTrue(detect("ios", "FirebaseAnalyticsExtra").isEmpty());
    }

    @Test
    void exactCoordinatesAndNamespacesRespectPlatformBoundaries() {
        String auth = "com.google.firebase:firebase-auth";
        Assertions.assertEquals("firebase_auth", detect("android", auth + ":25.0.0").getFirst().getSdkCode());
        Assertions.assertTrue(detect("ios", auth).isEmpty());
        List<String> nearMatch = List.of(auth + "-fake");
        SdkFingerprintMatcher.MatchResult unknown = matcher.match("android", nearMatch, snapshot);
        Assertions.assertTrue(unknown.getDetectedSdks().isEmpty());
        Assertions.assertEquals(nearMatch, unknown.getUnknownDependencies());
        Assertions.assertTrue(detect("android", "FirebaseCore").isEmpty());
        Assertions.assertTrue(detect("ios", "in_app_purchase").isEmpty());
        Assertions.assertTrue(detect("android", "com.google.firebase.analyticsFake.App").isEmpty());
        Assertions.assertEquals("firebase_analytics",
                detect("android", "com.google.firebase.analytics.App").getFirst().getSdkCode());
    }

    @Test
    void wrapperVersionsNeverSatisfyNativeThresholds() {
        DetectedSdkVO wrapper = detect("ios", "flutter_stripe:99.0.0").getFirst();
        Assertions.assertNull(wrapper.getDetectedVersion());
        Assertions.assertNull(wrapper.getVersionCompliant());
        Assertions.assertEquals("BASELINE", wrapper.getVersionKind());
        DetectedSdkVO billing = detect("android", "com.android.billingclient:billing:7.1.0").getFirst();
        Assertions.assertEquals("STORE_MINIMUM", billing.getVersionKind());
        Assertions.assertEquals(Boolean.FALSE, billing.getVersionCompliant());
    }

    @Test
    void effectiveWindowIsHalfOpenAndRecommendationsNeverBlock() {
        LocalDate start = LocalDate.of(2026, 1, 1);
        LocalDate end = start.plusDays(1);
        VersionRule advisory = new VersionRule("ios", "RECOMMENDED", "3", "sample", null, null, "DOC");
        VersionRule required = new VersionRule("ios", "STORE_MINIMUM", "2", "sample", start, end, "DOC");
        List<VersionRule> rules = List.of(advisory, required);
        SdkCatalogModel module = new SdkCatalogModel();
        module.setVersionRules(rules);
        Assertions.assertNull(SdkFingerprintMatcher.minimum(module, "ios", start.minusDays(1)));
        Assertions.assertSame(required, SdkFingerprintMatcher.minimum(module, "ios", start));
        Assertions.assertNull(SdkFingerprintMatcher.minimum(module, "ios", end));
    }

    @Test
    void disclosureUsesOnlyTheDocumentedNativeVersion() {
        ArtifactGenerator generator = new ArtifactGenerator();
        ScanFacts facts = new ScanFacts();
        List<DetectedSdkVO> current = detect("android", "google_admob:25.6.0");
        List<DetectedSdkVO> other = detect("android", "google_admob:24.0.0");
        List<DetectedSdkVO> unknown = detect("android", "google_mobile_ads:25.6.0");
        String field = "PSL_DATA_TYPE_SHARED,DIAGNOSTICS,";
        Assertions.assertTrue(generator.generate(facts, current, snapshot).getGoogleDataSafetyCsv().contains(field));
        Assertions.assertFalse(generator.generate(facts, other, snapshot).getGoogleDataSafetyCsv().contains(field));
        Assertions.assertFalse(generator.generate(facts, unknown, snapshot).getGoogleDataSafetyCsv().contains(field));
    }

    /** 逐项核对已冻结的名单，另以外部名称样本防止数据库映射自证。 */
    @Test
    void replayChecksEveryAppleNameWithVersionsAndNearMisses() {
        Assertions.assertEquals(86, snapshot.getAppleList().entries().size());
        Assertions.assertEquals(86, matcher.coveredAppleModules(snapshot).size());
        for (AppleSdkList.Entry entry : snapshot.getAppleList().entries()) {
            String id = entry.identifier();
            DetectedSdkVO unversioned = single(id + ".framework", entry.sdkCode());
            Assertions.assertNull(unversioned.getVersionCompliant(), id);
            Assertions.assertNull(unversioned.getDetectedVersion(), id);
            DetectedSdkVO fixed = single("Frameworks/" + id + ".xcframework:10.4.2", entry.sdkCode());
            Assertions.assertEquals("10.4.2", fixed.getDetectedVersion(), id);
            assertNoMatch(id + "Fake");
            assertNoMatch("Fake" + id);
            List<String> duplicate = List.of(id + ":1.0", id + ":2.0");
            SdkFingerprintMatcher.MatchResult mixed = matcher.match("ios", duplicate, snapshot);
            Set<String> expected = Set.of("1.0", "2.0");
            Assertions.assertEquals(expected, mixed.getDetectedSdks().getFirst().getDetectedVersions(), id);
        }
    }

    @Test
    void rangesRemainUnknownAndCrossPlatformNamesAreNotNativeEvidence() {
        for (String input : List.of("FirebaseAuth:^11.2", "FirebaseAuth@~11.2", "FirebaseAuth:11.+")) {
            DetectedSdkVO sdk = single(input, "firebase_auth");
            Assertions.assertNull(sdk.getDetectedVersion());
            Assertions.assertNull(sdk.getVersionCompliant());
        }
        Assertions.assertTrue(detect("android", "SnapKit").isEmpty());
        List<String> choices = List.of("com.android.billingclient:billing:8.1", "com.android.billingclient:billing:9.0");
        SdkFingerprintMatcher.MatchResult mixed = matcher.match("android", choices, snapshot);
        Assertions.assertNull(mixed.getDetectedSdks().getFirst().getVersionCompliant());
    }

    private DetectedSdkVO single(String raw, String code) {
        List<DetectedSdkVO> hits = detect("ios", raw);
        Assertions.assertEquals(1, hits.size(), raw);
        DetectedSdkVO hit = hits.getFirst();
        Assertions.assertEquals(code, hit.getSdkCode(), raw);
        return hit;
    }

    private void assertNoMatch(String raw) {
        List<String> sample = List.of(raw);
        SdkFingerprintMatcher.MatchResult result = matcher.match("ios", sample, snapshot);
        Assertions.assertTrue(result.getDetectedSdks().isEmpty(), raw);
        Assertions.assertTrue(result.getAmbiguousDependencies().isEmpty(), raw);
    }

    @ParameterizedTest
    @CsvSource({
        "Podfile.lock,Firebase/CoreOnly:11.0.0,firebase_core", "Podfile.lock,Firebase/Auth:11.0.0,firebase_auth",
        "Podfile.lock,Firebase/Firestore:11.0.0,firebase_firestore", "Podfile.lock,lottie-ios:4.0.0,ios_lottie",
        "Podfile.lock,BoringSSL-GRPC:0.0.36,ios_boringssl", "Podfile.lock,gRPC-C++:1.61,ios_grpcpp",
        "Podfile.lock,PromisesObjC,ios_fblpromises", "Podfile.lock,PromisesSwift,ios_promises",
        "Podfile.lock,FBSDKCoreKit,ios_fbsdkcorekit", "Podfile.lock,FBSDKLoginKit,facebook_login",
        "Podfile.lock,IronSourceSDK,ironsource_levelplay", "Podfile.lock,SnapKit,ios_snapkit",
        "pubspec.lock,snapkit,snapchat_ads", "pubspec.lock,device_info_plus,ios_device_info_plus",
        "package.json,@react-native-firebase/analytics,firebase_analytics", "Podfile.lock,RxSwift,ios_rxswift",
        "Podfile.lock,FirebaseCoreInternal,ios_firebasecoreinternal", "Podfile.lock,FirebaseCoreExtension,ios_firebasecoreextension",
        "Podfile.lock,OneSignalCore,ios_onesignalcore", "Podfile.lock,OneSignalExtension,ios_onesignalextension"
    })
    void curatedIdentities(String file, String raw, String expected) {
        ScanFacts facts = fromFile(file, raw, EvidenceSource.PROJECT_CONFIG);
        List<DetectedSdkVO> hits = matcher.match(facts, snapshot).getDetectedSdks();
        Assertions.assertEquals(1, hits.size(), file + raw);
        Assertions.assertEquals(expected, hits.getFirst().getSdkCode());
    }

    @ParameterizedTest
    @CsvSource({
        "package.json,Toast", "package.json,SnapKit", "package.json,Charts", "package.json,Flutter",
        "package.json,google_admob", "package.json,FirebaseCore", "package.json,Promises",
        "pubspec.lock,Alamofire", "pubspec.lock,google_admob", "pubspec.lock,FirebaseAuth",
        "Podfile.lock,Firebase/CoreOnlyExtra", "Podfile.lock,GoogleSignInSupport", "Podfile.lock,RxSwiftExt",
        "Podfile.lock,OneSignalExtensionHelper", "Podfile.lock,SnapKitPlus", "Podfile.lock,FBSDKLoginKit2",
        "Package.resolved,firebase-ios-sdk", "Package.resolved,facebook-ios-sdk",
        "Package.resolved,google_mobile_ads", "Podfile.lock,flutter_stripe"
    })
    void curatedNonMatches(String file, String raw) {
        ScanFacts facts = fromFile(file, raw, EvidenceSource.PROJECT_CONFIG);
        SdkFingerprintMatcher.MatchResult result = matcher.match(facts, snapshot);
        Assertions.assertTrue(result.getDetectedSdks().isEmpty(), raw);
        Assertions.assertTrue(result.getAmbiguousDependencies().isEmpty(), raw);
    }

    @Test
    void distinguishesUnresolvedSharedIdentifiersFromUnknownDependencies() {
        ScanFacts facts = fromFile("pubspec.lock", "google_mobile_ads:5.0", EvidenceSource.PROJECT_CONFIG);
        SdkFingerprintMatcher.MatchResult result = matcher.match(facts, snapshot);
        Assertions.assertTrue(result.getDetectedSdks().isEmpty());
        Assertions.assertTrue(result.getUnknownDependencies().isEmpty());
        List<String> candidates = result.getAmbiguousDependencies().get("google_mobile_ads:5.0");
        Assertions.assertEquals(3, candidates.size());
        Assertions.assertTrue(candidates.contains("google_ump"));
    }

    @Test
    void frameworkPathsAreNotSatisfiedByApplicationOrSiblingManifest() {
        ScanFacts facts = fromFile("Payload/Demo.app", "FirebaseCore", EvidenceSource.BINARY);
        String folder = "Payload/Demo.app/Frameworks/FirebaseCore.framework";
        String other = "Payload/Demo.app/PlugIns/Ext.appex/Frameworks/FirebaseCore.framework";
        String missing = "Payload/Demo.app/PrivacyInfo.xcprivacy";
        String actual = other + "/PrivacyInfo.xcprivacy";
        Map<String, String> manifests = Map.of(folder, missing, other, actual);
        facts.setSdkManifestFiles(manifests);
        DetectedSdkVO hit = matcher.match(facts, snapshot).getDetectedSdks().getFirst();
        Assertions.assertEquals("FirebaseCore", hit.getAppleRequirement());
        Assertions.assertEquals("", hit.getManifestFiles().get(folder));
        Assertions.assertEquals(actual, hit.getManifestFiles().get(other));
    }

    @Test
    void matchingUsesDeclaredScopeEvenIfTheFileNameSuggestsAnotherEcosystem() {
        ScanFacts facts = fromScope("Podfile.lock", "FirebaseCore", EvidenceScope.NPM);
        Assertions.assertTrue(matcher.match(facts, snapshot).getDetectedSdks().isEmpty());
        ScanFacts pod = fromScope("package.json", "FirebaseCore", EvidenceScope.COCOAPODS);
        List<DetectedSdkVO> hits = matcher.match(pod, snapshot).getDetectedSdks();
        Assertions.assertEquals("firebase_core", hits.getFirst().getSdkCode());
    }

    private ScanFacts fromFile(String file, String raw, EvidenceSource source) {
        EvidenceScope scope = switch (file) {
            case "package.json" -> EvidenceScope.NPM;
            case "pubspec.lock" -> EvidenceScope.FLUTTER;
            case "Podfile.lock" -> EvidenceScope.COCOAPODS;
            case "Package.resolved" -> EvidenceScope.SWIFT_PM;
            default -> EvidenceScope.IPA;
        };
        Assertions.assertEquals(source, scope.getSource());
        return fromScope(file, raw, scope);
    }

    private ScanFacts fromScope(String file, String raw, EvidenceScope scope) {
        ScanFacts facts = new ScanFacts();
        facts.setPlatform("ios");
        List<String> dependencies = List.of(raw);
        facts.setRawDependencies(dependencies);
        ScanEvidence evidence = new ScanEvidence(EvidenceCode.RAW_DEPENDENCIES, scope.getSource(), scope, null, CollectionStatus.COMPLETE,
                null, file, Instant.EPOCH, "test", "sample", null, EvidenceConfidence.OBSERVED, true);
        facts.getEvidence().getObservations().add(evidence);
        return facts;
    }

    private List<DetectedSdkVO> detect(String platform, String dependency) {
        List<String> input = List.of(dependency);
        return matcher.match(platform, input, snapshot).getDetectedSdks();
    }
}
