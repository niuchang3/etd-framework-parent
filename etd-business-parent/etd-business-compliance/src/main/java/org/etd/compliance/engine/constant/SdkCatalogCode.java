package org.etd.compliance.engine.constant;

import java.util.Set;

/** SDK 资料库的协议编码，不作为扫描结论。 */
public final class SdkCatalogCode {
    public static final String EXACT = "EXACT";
    public static final String NAMESPACE = "NAMESPACE";
    public static final String GRADLE = "androidGradleCoordinates";
    public static final String META_INF = "androidMetaInfModules";
    public static final String MANIFEST = "androidManifestPrefixes";
    public static final String META_PREFIX = "androidMetaInfPrefixes";
    public static final String APPLE_COMPONENT = "APPLE_COMPONENT";
    public static final String APPLE_SOURCE = "APPLE_LIST";
    public static final String FRAMEWORK = "iosFrameworks";
    public static final String POD = "iosPodsOrSpm";
    public static final String FLUTTER = "flutterPubPackages";
    public static final String NPM = "npmPackages";
    /** Unity Package Manager 工程依赖，包版本不代表平台原生版本。 */
    public static final String UNITY = "unityPackages";
    public static final Set<String> IOS = Set.of(FRAMEWORK, POD);
    public static final Set<String> ANDROID = Set.of(GRADLE, META_INF, MANIFEST, META_PREFIX);
    public static final Set<String> WRAPPERS = Set.of(FLUTTER, NPM, UNITY);
    public static final String BASELINE = "BASELINE";
    public static final String STORE_MINIMUM = "STORE_MINIMUM";
    public static final Set<String> VERSION_KINDS = Set.of(BASELINE, STORE_MINIMUM, "VENDOR_END",
            "RECOMMENDED", "CURRENT", "CERTIFIED");
    public static final String REQUIRED_REASON = "REQUIRED_REASON";
    public static final String TRACKING_DOMAIN = "TRACKING_DOMAIN";
    public static final String APP_ADS_TXT = "APP_ADS_TXT";
    public static final String SKADNETWORK = "SKADNETWORK";
    public static final Set<String> POLICY_KINDS = Set.of(REQUIRED_REASON, TRACKING_DOMAIN, APP_ADS_TXT,
            SKADNETWORK, "CMP", "UMP", "CHILDREN", "CERTIFICATION");
    public static final String OPTIONAL = "OPTIONAL";
    public static final Set<String> ACTIVATIONS = Set.of("DEFAULT", OPTIONAL, "UNCONFIRMED");
    public static final Set<String> RELATIONS = Set.of("DIRECT", "TRANSITIVE");

    private SdkCatalogCode() {
    }
}
