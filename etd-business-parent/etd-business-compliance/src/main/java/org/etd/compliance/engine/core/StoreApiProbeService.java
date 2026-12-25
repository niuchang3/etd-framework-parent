package org.etd.compliance.engine.core;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Base64;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.etd.compliance.engine.config.ComplianceProbeProperties;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.controller.dto.AppleStoreConnectCredentialDTO;
import org.etd.compliance.engine.controller.dto.GooglePlayCredentialDTO;
import org.etd.compliance.engine.controller.dto.ScanRequestDTO;
import org.etd.compliance.engine.controller.vo.StoreApiProbeVO;
import org.springframework.stereotype.Component;

/** 商店公开查询（iTunes Lookup）与官方只读 API（App Store Connect / Google Play）实时采集器。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StoreApiProbeService {

    private static final String APPLE_ASC_BASE = "https://api.appstoreconnect.apple.com/v1";
    private static final String ITUNES_LOOKUP_BASE = "https://itunes.apple.com/lookup?bundleId=";
    private static final String GOOGLE_OAUTH_TOKEN_URL = "https://oauth2.googleapis.com/token";
    private static final String GOOGLE_REPORTING_BASE = "https://playdeveloperreporting.googleapis.com/v1beta1";
    private static final String GOOGLE_SCOPES =
            "https://www.googleapis.com/auth/playdeveloperreporting "
                    + "https://www.googleapis.com/auth/androidpublisher";
    private static final int JWT_TTL_SECONDS = 900;
    private final ComplianceProbeProperties properties;
    private final ObjectMapper objectMapper;

    /** 根据请求配置自动选择：Apple 只读 API、Google Play 只读 API 或免授权公开商店查询。 */
    public StoreApiProbeVO probeIfConfigured(ScanRequestDTO request) {
        if (request == null || Boolean.TRUE.equals(request.getSkipDomainProbe())) {
            return null;
        }
        String platform = request.getPlatform();
        if (ComplianceEngineConstant.PLATFORM_IOS.equalsIgnoreCase(platform)) {
            if (hasValidAppleCredential(request.getAppleStoreCredential())) {
                return probeAppleStoreConnect(request);
            }
            if (Boolean.TRUE.equals(request.getEnablePublicStoreLookup())) {
                return probeApplePublicLookup(request);
            }
            return null;
        }
        if (ComplianceEngineConstant.PLATFORM_ANDROID.equalsIgnoreCase(platform)
                && hasValidGoogleCredential(request.getGooglePlayCredential())) {
            return probeGooglePlayApi(request);
        }
        return null;
    }

    /** 免授权公开查询：通过 Apple iTunes Lookup API 拉取已上架 iOS 应用的公开元数据并回填。 */
    public StoreApiProbeVO probeApplePublicLookup(ScanRequestDTO request) {
        StoreApiProbeVO vo = new StoreApiProbeVO();
        vo.setProvider(ComplianceEngineConstant.STORE_API_APPLE_PUBLIC);
        try {
            String encodedId = URLEncoder.encode(request.getAppIdentifier().trim(), StandardCharsets.UTF_8);
            HttpResult res = executeHttp("GET", ITUNES_LOOKUP_BASE + encodedId, null, null);
            if (res.statusCode != 200 || res.body == null) {
                vo.setErrorMessage(res.error != null ? res.error : "HTTP " + res.statusCode);
                return vo;
            }
            applyItunesLookupResponse(res.body, vo);
            return vo;
        } catch (Exception ex) {
            log.debug("Apple public lookup failed for {}: {}", request.getAppIdentifier(), ex.getMessage());
            vo.setErrorMessage("Public store lookup failed: " + ex.getMessage());
            return vo;
        }
    }

    void applyItunesLookupResponse(String jsonBody, StoreApiProbeVO vo) throws Exception {
        JsonNode root = objectMapper.readTree(jsonBody);
        JsonNode results = root.path("results");
        if (!results.isArray() || results.isEmpty()) {
            vo.setErrorMessage("App not found in public App Store catalog");
            return;
        }
        JsonNode app = results.get(0);
        vo.setConnected(true);
        vo.setStoreAppName(app.path("trackName").asText(null));
        vo.setStoreVersion(app.path("version").asText(null));
        vo.setLastUpdatedAt(app.path("currentVersionReleaseDate").asText(null));
        vo.setAgeRating(app.path("contentAdvisoryRating").asText(null));
        vo.setStoreDescription(app.path("description").asText(null));
        vo.setStoreSupportUrl(app.path("sellerUrl").asText(null));
    }

    private StoreApiProbeVO probeAppleStoreConnect(ScanRequestDTO request) {
        StoreApiProbeVO vo = new StoreApiProbeVO();
        vo.setProvider(ComplianceEngineConstant.STORE_API_APPLE_ASC);
        try {
            String jwt = signAppleEs256Jwt(request.getAppleStoreCredential());
            String bearer = "Bearer " + jwt;
            String encodedBundle = URLEncoder.encode(request.getAppIdentifier().trim(), StandardCharsets.UTF_8);
            HttpResult appRes = executeHttp("GET", APPLE_ASC_BASE + "/apps?filter[bundleId]=" + encodedBundle, bearer, null);
            if (appRes.statusCode != 200 || appRes.body == null) {
                vo.setErrorMessage("ASC HTTP " + appRes.statusCode);
                return vo;
            }
            JsonNode appData = objectMapper.readTree(appRes.body).path("data");
            if (!appData.isArray() || appData.isEmpty()) {
                vo.setErrorMessage("Bundle ID not found under provided App Store Connect key");
                return vo;
            }
            String appId = appData.get(0).path("id").asText("");
            if (appId.isBlank()) {
                vo.setErrorMessage("Missing App Store Connect app identifier");
                return vo;
            }
            vo.setConnected(true);
            vo.setStoreAppName(appData.get(0).path("attributes").path("name").asText(null));
            fetchAppleIapAndSubscriptions(appId, bearer, vo);
            try {
                fetchAppleLatestVersionMetadata(appId, bearer, vo);
            } catch (Exception ex) {
                log.debug("App Store Connect version metadata unavailable");
            }
            return vo;
        } catch (Exception ex) {
            vo.setErrorMessage("App Store Connect probe failed");
            return vo;
        }
    }

    private void fetchAppleIapAndSubscriptions(String appId, String bearer, StoreApiProbeVO vo) {
        HttpResult iapRes = executeHttp(
                "GET", APPLE_ASC_BASE + "/apps/" + appId + "/inAppPurchasesV2?limit=200", bearer, null);
        HttpResult subRes = executeHttp(
                "GET", APPLE_ASC_BASE + "/apps/" + appId + "/subscriptionGroups?include=subscriptions&limit=50",
                bearer, null);
        boolean products = readProducts(iapRes, false, vo);
        boolean subscriptions = readProducts(subRes, true, vo);
        vo.setIapQueryComplete(products && subscriptions);
    }

    private boolean readProducts(HttpResult response, boolean subscriptions, StoreApiProbeVO vo) {
        try {
            if (response.statusCode == 200 && response.body != null) {
                return collectAppleProducts(response.body, subscriptions, vo);
            }
        } catch (Exception ex) {
            log.debug("Invalid App Store Connect product response");
        }
        vo.setErrorMessage("Incomplete App Store Connect product query");
        return false;
    }

    boolean collectAppleProducts(String body, boolean subscriptions, StoreApiProbeVO vo) throws Exception {
        JsonNode page = objectMapper.readTree(body);
        JsonNode products = subscriptions ? page.path("included") : page.path("data");
        boolean complete = completePage(page);
        Set<String> resolved = new HashSet<>();
        for (JsonNode item : products) {
            JsonNode attrs = item.path("attributes");
            String product = attrs.path("productId").asText("");
            String state = attrs.path("state").asText("");
            String id = item.path("id").asText("");
            if (product.isBlank() || state.isBlank() || id.isBlank()
                    || (subscriptions && !"subscriptions".equals(item.path("type").asText()))) {
                complete = false;
                continue;
            }
            resolved.add(id);
            if (vo.getIapProductStates().putIfAbsent(product, state) != null) {
                complete = false;
            }
        }
        if (subscriptions) {
            return complete && completeSubscriptions(page, resolved);
        }
        return complete;
    }

    private boolean completeSubscriptions(JsonNode page, Set<String> resolved) {
        for (JsonNode group : page.path("data")) {
            JsonNode subscriptions = group.path("relationships").path("subscriptions");
            if (!completePage(subscriptions)) {
                return false;
            }
            for (JsonNode reference : subscriptions.path("data")) {
                if (!resolved.remove(reference.path("id").asText())) {
                    return false;
                }
            }
        }
        return resolved.isEmpty();
    }

    private boolean completePage(JsonNode page) {
        JsonNode data = page.path("data");
        JsonNode total = page.path("meta").path("paging").path("total");
        return data.isArray() && !page.path("links").hasNonNull("next")
                && (total.isMissingNode() || total.asInt(-1) == data.size());
    }

    private void fetchAppleLatestVersionMetadata(
            String appId, String bearer, StoreApiProbeVO vo) throws Exception {
        String url = APPLE_ASC_BASE + "/apps/" + appId
                + "/appStoreVersions?limit=1&include=appStoreReviewDetail,appStoreVersionLocalizations";
        HttpResult verRes = executeHttp("GET", url, bearer, null);
        if (verRes.statusCode != 200 || verRes.body == null) {
            return;
        }
        JsonNode root = objectMapper.readTree(verRes.body);
        JsonNode data = root.path("data");
        if (data.isArray() && !data.isEmpty()) {
            JsonNode attrs = data.get(0).path("attributes");
            vo.setStoreVersion(attrs.path("versionString").asText(null));
            vo.setLastUpdatedAt(attrs.path("createdDate").asText(null));
        }
        applyAppleIncludedVersionDetails(root.path("included"), vo);
    }

    private void applyAppleIncludedVersionDetails(JsonNode included, StoreApiProbeVO vo) {
        if (!included.isArray()) {
            return;
        }
        for (JsonNode node : included) {
            String type = node.path("type").asText("");
            JsonNode attrs = node.path("attributes");
            if ("appStoreReviewDetails".equals(type)) {
                boolean demoRequired = attrs.path("demoAccountRequired").asBoolean(false);
                boolean hasUser = !attrs.path("demoAccountName").asText("").isBlank();
                vo.setDemoAccountConfigured(!demoRequired || hasUser);
            } else if ("appStoreVersionLocalizations".equals(type)) {
                vo.setStoreDescription(attrs.path("description").asText(null));
                vo.setStoreSupportUrl(attrs.path("supportUrl").asText(null));
            }
        }
    }

    private StoreApiProbeVO probeGooglePlayApi(ScanRequestDTO request) {
        StoreApiProbeVO vo = new StoreApiProbeVO();
        vo.setProvider(ComplianceEngineConstant.STORE_API_GOOGLE_PLAY);
        try {
            String accessToken = exchangeGoogleAccessToken(request.getGooglePlayCredential());
            String bearer = "Bearer " + accessToken;
            String pkg = URLEncoder.encode(request.getAppIdentifier().trim(), StandardCharsets.UTF_8);
            LocalDate day = LocalDate.now(ZoneId.of("America/Los_Angeles")).minusDays(VitalsMetric.REPORT_LAG_DAYS);
            vo.setVitalsWindowEnd(day);
            String endpoint = GOOGLE_REPORTING_BASE + "/apps/" + pkg;
            vo.setUserPerceivedCrashRate(fetchRate(endpoint, bearer, VitalsMetric.CRASH, day, vo));
            vo.setUserPerceivedAnrRate(fetchRate(endpoint, bearer, VitalsMetric.ANR, day, vo));
        } catch (Exception ex) {
            vo.setErrorMessage("Google Play API probe failed");
        }
        return vo;
    }

    private Double fetchRate(String base, String bearer, VitalsMetric metric, LocalDate day, StoreApiProbeVO vo) {
        try {
            String payload = metric.payload(objectMapper, day);
            HttpResult result = executeHttp("POST", base + metric.path, bearer, payload);
            if (result.statusCode == 200 && result.body != null) {
                vo.setConnected(true);
                JsonNode response = objectMapper.readTree(result.body);
                return metric.rate(response, day);
            }
        } catch (Exception ex) {
            log.debug("Invalid Google Play {} response", metric);
        }
        vo.setErrorMessage("Google Vitals query failed");
        return null;
    }

    String signAppleEs256Jwt(AppleStoreConnectCredentialDTO cred) throws Exception {
        long now = Instant.now().getEpochSecond();
        Map<String, Object> header = new LinkedHashMap<String, Object>();
        header.put("alg", "ES256");
        header.put("kid", cred.getKeyId().trim());
        header.put("typ", "JWT");

        Map<String, Object> payload = new LinkedHashMap<String, Object>();
        payload.put("iss", cred.getIssuerId().trim());
        payload.put("iat", now);
        payload.put("exp", now + JWT_TTL_SECONDS);
        payload.put("aud", "appstoreconnect-v1");

        String signingInput = base64Url(objectMapper.writeValueAsBytes(header))
                + "." + base64Url(objectMapper.writeValueAsBytes(payload));
        PrivateKey privateKey = parsePkcs8PrivateKey(cred.getPrivateKeyPem(), "EC");
        Signature sig = Signature.getInstance("SHA256withECDSA");
        sig.initSign(privateKey);
        sig.update(signingInput.getBytes(StandardCharsets.UTF_8));
        byte[] derSig = sig.sign();
        byte[] rawSig = convertDerToP1363(derSig, 32);
        return signingInput + "." + base64Url(rawSig);
    }

    String signGoogleRs256Assertion(String clientEmail, String privateKeyPem) throws Exception {
        long now = Instant.now().getEpochSecond();
        Map<String, Object> header = new LinkedHashMap<String, Object>();
        header.put("alg", "RS256");
        header.put("typ", "JWT");

        Map<String, Object> payload = new LinkedHashMap<String, Object>();
        payload.put("iss", clientEmail.trim());
        payload.put("scope", GOOGLE_SCOPES);
        payload.put("aud", GOOGLE_OAUTH_TOKEN_URL);
        payload.put("iat", now);
        payload.put("exp", now + JWT_TTL_SECONDS);

        String signingInput = base64Url(objectMapper.writeValueAsBytes(header))
                + "." + base64Url(objectMapper.writeValueAsBytes(payload));
        PrivateKey privateKey = parsePkcs8PrivateKey(privateKeyPem, "RSA");
        Signature sig = Signature.getInstance("SHA256withRSA");
        sig.initSign(privateKey);
        sig.update(signingInput.getBytes(StandardCharsets.UTF_8));
        return signingInput + "." + base64Url(sig.sign());
    }

    private String exchangeGoogleAccessToken(GooglePlayCredentialDTO cred) throws Exception {
        JsonNode sa = objectMapper.readTree(cred.getServiceAccountJson());
        String email = sa.path("client_email").asText("");
        String keyPem = sa.path("private_key").asText("");
        if (email.isBlank() || keyPem.isBlank()) {
            throw new IllegalArgumentException("Invalid Google Service Account JSON");
        }
        String assertion = signGoogleRs256Assertion(email, keyPem);
        String formBody = "grant_type="
                + URLEncoder.encode("urn:ietf:params:oauth:grant-type:jwt-bearer", StandardCharsets.UTF_8)
                + "&assertion=" + URLEncoder.encode(assertion, StandardCharsets.UTF_8);
        HttpResult res = executeFormPost(GOOGLE_OAUTH_TOKEN_URL, formBody);
        if (res.statusCode != 200 || res.body == null) {
            throw new IllegalStateException("Google OAuth token exchange failed: HTTP " + res.statusCode);
        }
        String token = objectMapper.readTree(res.body).path("access_token").asText("");
        if (token.isBlank()) {
            throw new IllegalStateException("Google OAuth response missing access_token");
        }
        return token;
    }

    private PrivateKey parsePkcs8PrivateKey(String pem, String algorithm) throws Exception {
        String cleaned = pem
                .replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replaceAll("\\s+", "");
        byte[] decoded = Base64.getDecoder().decode(cleaned);
        PKCS8EncodedKeySpec spec = new PKCS8EncodedKeySpec(decoded);
        return KeyFactory.getInstance(algorithm).generatePrivate(spec);
    }

    byte[] convertDerToP1363(byte[] der, int componentLength) {
        if (der.length < 8 || der[0] != 0x30) {
            throw new IllegalArgumentException("Invalid DER ECDSA signature");
        }
        int offset = (der[1] & 0x80) != 0 ? 2 + (der[1] & 0x7f) : 2;
        if (der[offset] != 0x02) {
            throw new IllegalArgumentException("Invalid DER R marker");
        }
        int rLen = der[offset + 1] & 0xff;
        int rStart = offset + 2;
        int sTag = rStart + rLen;
        if (der[sTag] != 0x02) {
            throw new IllegalArgumentException("Invalid DER S marker");
        }
        int sLen = der[sTag + 1] & 0xff;
        int sStart = sTag + 2;

        byte[] out = new byte[componentLength * 2];
        copyUnsignedInt(der, rStart, rLen, out, 0, componentLength);
        copyUnsignedInt(der, sStart, sLen, out, componentLength, componentLength);
        return out;
    }

    private void copyUnsignedInt(byte[] src, int srcOff, int srcLen, byte[] dst, int dstOff, int targetLen) {
        int actualOff = srcOff;
        int actualLen = srcLen;
        while (actualLen > targetLen && src[actualOff] == 0) {
            actualOff++;
            actualLen--;
        }
        int pad = targetLen - actualLen;
        System.arraycopy(src, actualOff, dst, dstOff + Math.max(0, pad), Math.min(actualLen, targetLen));
    }

    private boolean hasValidAppleCredential(AppleStoreConnectCredentialDTO cred) {
        return cred != null
                && !isBlank(cred.getIssuerId())
                && !isBlank(cred.getKeyId())
                && !isBlank(cred.getPrivateKeyPem());
    }

    private boolean hasValidGoogleCredential(GooglePlayCredentialDTO cred) {
        return cred != null && !isBlank(cred.getServiceAccountJson());
    }

    private HttpResult executeHttp(String method, String urlString, String authHeader, String jsonBody) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) URI.create(urlString).toURL().openConnection();
            conn.setRequestMethod(method);
            conn.setConnectTimeout(properties.getConnectTimeoutMs());
            conn.setReadTimeout(properties.getReadTimeoutMs());
            conn.setRequestProperty("Accept", "application/json");
            if (authHeader != null) {
                conn.setRequestProperty("Authorization", authHeader);
            }
            if (jsonBody != null) {
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(jsonBody.getBytes(StandardCharsets.UTF_8));
                }
            }
            int status = conn.getResponseCode();
            InputStream stream = status >= 400 ? conn.getErrorStream() : conn.getInputStream();
            String body = stream == null ? null : readBoundedBody(stream);
            return new HttpResult(status, body, null);
        } catch (Exception ex) {
            return new HttpResult(0, null, ex.getMessage());
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private HttpResult executeFormPost(String urlString, String formBody) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) URI.create(urlString).toURL().openConnection();
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setConnectTimeout(properties.getConnectTimeoutMs());
            conn.setReadTimeout(properties.getReadTimeoutMs());
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            try (OutputStream os = conn.getOutputStream()) {
                os.write(formBody.getBytes(StandardCharsets.UTF_8));
            }
            int status = conn.getResponseCode();
            InputStream stream = status >= 400 ? conn.getErrorStream() : conn.getInputStream();
            String body = stream == null ? null : readBoundedBody(stream);
            return new HttpResult(status, body, null);
        } catch (Exception ex) {
            return new HttpResult(0, null, ex.getMessage());
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private String readBoundedBody(InputStream inputStream) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int total = 0;
        int limit = properties.getMaxBodyBytes();
        int read;
        while ((read = inputStream.read(buffer)) != -1) {
            int remaining = limit - total;
            if (remaining <= 0) {
                break;
            }
            int toWrite = Math.min(read, remaining);
            output.write(buffer, 0, toWrite);
            total += toWrite;
        }
        return output.toString(StandardCharsets.UTF_8);
    }

    private String base64Url(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static final class HttpResult {
        private final int statusCode;
        private final String body;
        private final String error;

        private HttpResult(int statusCode, String body, String error) {
            this.statusCode = statusCode;
            this.body = body;
            this.error = error;
        }
    }
}
