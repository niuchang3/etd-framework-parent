package org.etd.compliance.engine.core;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.etd.compliance.engine.constant.CollectionIssue;
import org.etd.compliance.engine.constant.CollectionStatus;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.constant.EvidenceCode;
import org.etd.compliance.engine.constant.EvidenceKind;
import org.etd.compliance.engine.constant.EvidenceScope;
import org.etd.compliance.engine.controller.dto.EvidenceInputDTO;
import org.etd.compliance.engine.controller.dto.ScanRequestDTO;
import org.etd.framework.common.core.exception.ApiRuntimeException;

/** 应用采集协议的来源、平台和字段白名单。范围只描述本次输入，不能外推为整项应用已检查。 */
final class EvidenceProtocol {
    private static final Pattern LOCATION = Pattern.compile(EvidenceInputDTO.LOCATION_PATTERN);
    private static final String SDK_MANIFEST = "/PrivacyInfo.xcprivacy";

    /** 浏览器只运行静态采集，不能申报外部专项检查。 */
    private static final String WEB_PREFIX = "web-";
    /** 探测异常和商店响应原因只有服务端可以使用。 */
    private static final Set<CollectionIssue> CLIENT_ISSUES = Set.of(
            CollectionIssue.MISSING_INPUT, CollectionIssue.LIMITED_SCOPE, CollectionIssue.PARSE_FAILED);
    private static final Set<EvidenceCode> IOS_PACKAGE = Set.of(
            EvidenceCode.APP_DISPLAY_NAME, EvidenceCode.IOS_BUILD_NUMBER,
            EvidenceCode.MANIFEST_KEYS, EvidenceCode.SKADNETWORK_IDS,
            EvidenceCode.AD_MOB_APP_ID, EvidenceCode.HAS_CONSENT_MODE_V2_KEYS,
            EvidenceCode.FACEBOOK_AUTO_LOG_APP_EVENTS_ENABLED, EvidenceCode.ATS_ALLOWS_ARBITRARY_LOADS,
            EvidenceCode.BACKGROUND_MODES, EvidenceCode.QUERY_SCHEMES,
            EvidenceCode.IOS_BUILD_SDK_VERSION, EvidenceCode.IOS_MINIMUM_OS_VERSION,
            EvidenceCode.REGISTERED_URL_SCHEMES, EvidenceCode.BONJOUR_SERVICES,
            EvidenceCode.HAS_PRIVACY_MANIFEST, EvidenceCode.DECLARED_REQUIRED_REASON_APIS,
            EvidenceCode.ENTITLEMENTS, EvidenceCode.SDK_MANIFEST_FILES,
            EvidenceCode.DETECTED_REQUIRED_REASON_APIS, EvidenceCode.MISSING_PURPOSE_STRINGS,
            EvidenceCode.DETECTED_PRIVATE_API_SYMBOLS, EvidenceCode.TEMPLATE_SPAM_INDICATORS,
            EvidenceCode.USES_STORE_KIT1, EvidenceCode.IS_WEB_VIEW_WRAPPER,
            EvidenceCode.BINARY_HYGIENE_FLAGS, EvidenceCode.RAW_DEPENDENCIES,
            EvidenceCode.DETECTED_SECRET_TYPES, EvidenceCode.DEV_ENDPOINTS,
            EvidenceCode.AD_TEST_MODE_INDICATORS, EvidenceCode.IOS_ICON_HAS_ALPHA_CHANNEL,
            EvidenceCode.PACKAGE_SIZE_BYTES);
    private static final Set<EvidenceCode> ANDROID_PACKAGE = Set.of(
            EvidenceCode.APP_DISPLAY_NAME, EvidenceCode.ANDROID_MIN_SDK_VERSION, EvidenceCode.ANDROID_VERSION_CODE,
            EvidenceCode.TARGET_SDK_VERSION, EvidenceCode.PERMISSIONS,
            EvidenceCode.DEBUGGABLE, EvidenceCode.USES_CLEARTEXT_TRAFFIC,
            EvidenceCode.ALLOW_BACKUP, EvidenceCode.AD_MOB_APP_ID,
            EvidenceCode.HAS_CONSENT_MODE_V2_KEYS, EvidenceCode.FACEBOOK_AUTO_LOG_APP_EVENTS_ENABLED,
            EvidenceCode.UNPROTECTED_EXPORTED_COMPONENTS, EvidenceCode.REGISTERED_URL_SCHEMES,
            EvidenceCode.APP_LINK_HOSTS, EvidenceCode.UNVERIFIED_HTTP_LINK_HOSTS,
            EvidenceCode.FOREGROUND_SERVICE_TYPES, EvidenceCode.HAS_SERVICE_MISSING_FGS_TYPE,
            EvidenceCode.LOCKS_ORIENTATION_OR_NON_RESIZABLE, EvidenceCode.PACKAGE_SIZE_BYTES,
            EvidenceCode.HAS_NATIVE_SO_LIBS, EvidenceCode.NATIVE_ABIS,
            EvidenceCode.UNALIGNED16_KB_SO_LIBS, EvidenceCode.RAW_DEPENDENCIES,
            EvidenceCode.DETECTED_SECRET_TYPES, EvidenceCode.DEV_ENDPOINTS,
            EvidenceCode.DEBUG_SIGNED, EvidenceCode.USES_DEPRECATED_SAFETY_NET,
            EvidenceCode.AD_TEST_MODE_INDICATORS, EvidenceCode.ASI_SECURITY_FINDINGS,
            EvidenceCode.TEMPLATE_SPAM_INDICATORS, EvidenceCode.BINARY_HYGIENE_FLAGS);
    private static final Set<EvidenceCode> PLIST = Set.of(
            EvidenceCode.APP_DISPLAY_NAME, EvidenceCode.IOS_BUILD_NUMBER,
            EvidenceCode.SKADNETWORK_IDS, EvidenceCode.BACKGROUND_MODES, EvidenceCode.QUERY_SCHEMES,
            EvidenceCode.REGISTERED_URL_SCHEMES, EvidenceCode.BONJOUR_SERVICES, EvidenceCode.ATS_ALLOWS_ARBITRARY_LOADS,
            EvidenceCode.FACEBOOK_AUTO_LOG_APP_EVENTS_ENABLED,
            EvidenceCode.MANIFEST_KEYS, EvidenceCode.AD_MOB_APP_ID,
            EvidenceCode.IOS_MINIMUM_OS_VERSION, EvidenceCode.IOS_BUILD_SDK_VERSION,
            EvidenceCode.HAS_CONSENT_MODE_V2_KEYS);
    private static final Set<EvidenceCode> MANIFEST = Set.of(
            EvidenceCode.APP_DISPLAY_NAME, EvidenceCode.ANDROID_MIN_SDK_VERSION, EvidenceCode.ANDROID_VERSION_CODE,
            EvidenceCode.USES_CLEARTEXT_TRAFFIC, EvidenceCode.ALLOW_BACKUP,
            EvidenceCode.RAW_DEPENDENCIES, EvidenceCode.PERMISSIONS,
            EvidenceCode.TARGET_SDK_VERSION, EvidenceCode.DEBUGGABLE,
            EvidenceCode.AD_MOB_APP_ID, EvidenceCode.HAS_CONSENT_MODE_V2_KEYS);

    private EvidenceProtocol() {
    }

    /** 在归并和在线探测前验证整批，旧构建也不能绕过校验。 */
    static void validate(ScanRequestDTO request) {
        if (!ComplianceEngineConstant.EVIDENCE_PROTOCOL_VERSION.equals(request.getEvidenceProtocolVersion())) {
            throw new ApiRuntimeException("采集协议版本不支持，请更新采集端后重新采集");
        }
        if (request.getEvidence() == null) {
            throw new ApiRuntimeException("缺少证据列表");
        }
        for (EvidenceInputDTO item : request.getEvidence()) {
            validateScope(request.getPlatform(), item);
            validateStatus(item);
            validatePaths(item);
        }
    }

    private static void validateScope(String platform, EvidenceInputDTO item) {
        if (item == null || item.collectionScope() == null || item.evidenceCode() == null
                || item.collectionStatus() == null || item.collectorVersion() == null) {
            throw new ApiRuntimeException("采集记录缺少字段、范围、采集器或状态");
        }
        EvidenceScope scope = item.collectionScope();
        boolean supported = ComplianceEngineConstant.PLATFORM_BOTH.equals(scope.getPlatform())
                || scope.getPlatform().equals(platform);
        if (!supported || scope.getSource() != item.sourceType() || !allowsField(scope, item)) {
            throw new ApiRuntimeException("采集范围与来源、平台或字段不匹配 " + item.evidenceCode().getCode());
        }
        if (scope == EvidenceScope.ANDROID_MANIFEST && item.evidenceCode() == EvidenceCode.RAW_DEPENDENCIES
                && item.collectionStatus() == CollectionStatus.COMPLETE) {
            throw new ApiRuntimeException("独立清单不能证明完整依赖");
        }
    }

    private static boolean allowsField(EvidenceScope scope, EvidenceInputDTO item) {
        EvidenceCode code = item.evidenceCode();
        return switch (scope) {
            case IPA -> IOS_PACKAGE.contains(code);
            case XCARCHIVE -> IOS_PACKAGE.contains(code) && code != EvidenceCode.PACKAGE_SIZE_BYTES;
            case APK, AAB, XAPK, APKS -> ANDROID_PACKAGE.contains(code);
            case EXTERNAL_CHECKS -> code == EvidenceCode.BINARY_HYGIENE_FLAGS
                    && !item.collectorVersion().startsWith(WEB_PREFIX);
            case ANDROID_MANIFEST -> MANIFEST.contains(code);
            case INFO_PLIST -> PLIST.contains(code);
            case COCOAPODS, SWIFT_PM, GRADLE_RUNTIME, FLUTTER, NPM, NPM_LOCK, UNITY_MANIFEST, UNITY_LOCK ->
                    code == EvidenceCode.RAW_DEPENDENCIES;
            case FORM -> code.getKind() != EvidenceKind.ONLINE && code != EvidenceCode.SDK_MANIFEST_FILES
                    && code != EvidenceCode.BINARY_HYGIENE_FLAGS && code != EvidenceCode.ANDROID_MIN_SDK_VERSION
                    && code != EvidenceCode.ANDROID_VERSION_CODE && code != EvidenceCode.IOS_BUILD_NUMBER;
            case WEB_RESOURCE, STORE_BACKEND, PUBLIC_LISTING -> false;
        };
    }

    /** 嵌套的 SDK 清单值也必须位于对应组件目录中，空值仅表示未发现。 */
    private static void validatePaths(EvidenceInputDTO item) {
        if (item.sourceLocation() == null || item.sourceLocation().isBlank()
                || !LOCATION.matcher(item.sourceLocation()).matches()) {
            throw new ApiRuntimeException("采集位置必须为有效相对路径");
        }
        if (item.evidenceCode() != EvidenceCode.SDK_MANIFEST_FILES || item.value() == null) {
            return;
        }
        for (Map.Entry<String, JsonNode> entry : item.value().properties()) {
            String folder = entry.getKey();
            String path = entry.getValue().textValue();
            if (folder.isBlank() || !LOCATION.matcher(folder).matches()
                    || !path.isEmpty() && !path.equals(folder + SDK_MANIFEST)) {
                throw new ApiRuntimeException("组件清单路径与所在目录不一致");
            }
        }
    }

    /** 客户端异常仅接收枚举，禁止携带任意错误文本、异常栈或网络诊断。 */
    private static void validateStatus(EvidenceInputDTO item) {
        CollectionStatus status = item.collectionStatus();
        CollectionIssue issue = item.collectionIssue();
        boolean consistent = issue == null ? status == CollectionStatus.COMPLETE
                : issue.getStatus() == status && CLIENT_ISSUES.contains(issue);
        boolean supplied = item.value() != null && !item.value().isNull();
        boolean expected = status == CollectionStatus.COMPLETE || status == CollectionStatus.PARTIAL;
        if (!consistent || supplied != expected || supplied && !item.evidenceCode().getKind().accepts(item.value())) {
            throw new ApiRuntimeException("证据值、采集状态或原因不一致 " + item.evidenceCode().getCode());
        }
    }
}
