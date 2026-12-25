package org.etd.compliance.engine.core;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.etd.compliance.engine.config.ComplianceProbeProperties;
import org.etd.compliance.engine.constant.SdkCatalogCode;
import org.etd.compliance.engine.controller.vo.AppAdsTxtProbeVO;
import org.etd.compliance.engine.controller.vo.DetectedSdkVO;
import org.springframework.stereotype.Component;

/** 官网 app-ads.txt 与 robots.txt 在线探测器，内置 DNS 级内网 IP 拦截防止 SSRF。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DomainComplianceProber {

    private static final Pattern VALID_DOMAIN_PATTERN =
            Pattern.compile("^[a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?(\\.[a-zA-Z0-9-]{1,63})+$");

    private final ComplianceProbeProperties properties;

    /** 探测指定域名的 app-ads.txt 授权行以及 robots.txt 是否误拦截爬虫。 */
    public AppAdsTxtProbeVO probeAppAdsTxt(String rawDomain, List<String> expectedAdDomains) {
        return probeAppAdsTxt(rawDomain, expectedAdDomains, null);
    }

    /** 探测指定域名的 app-ads.txt（支持 IAB 子域回退根域与 AdMob Publisher ID 校验）及 robots.txt。 */
    public AppAdsTxtProbeVO probeAppAdsTxt(
            String rawDomain, List<String> expectedAdDomains, String adMobAppId) {
        AppAdsTxtProbeVO result = new AppAdsTxtProbeVO();
        String domain = normalizeDomain(rawDomain);
        result.setDomain(domain);
        if (domain == null || !VALID_DOMAIN_PATTERN.matcher(domain).matches()) {
            result.setErrorMessage("Invalid developer domain format");
            return result;
        }
        String effectiveDomain = domain;
        String appAdsUrl = "https://" + effectiveDomain + "/app-ads.txt";
        result.setAppAdsTxtUrl(appAdsUrl);

        if (!isPublicHostSafe(effectiveDomain)) {
            result.setErrorMessage("Blocked non-public or unresolvable host (SSRF protection)");
            return result;
        }

        HttpFetchResult appAdsFetch = fetchText(appAdsUrl, true);
        if (appAdsFetch.statusCode != 200) {
            String fallbackRoot = resolveFallbackRootDomain(effectiveDomain);
            if (fallbackRoot != null && isPublicHostSafe(fallbackRoot)) {
                String rootUrl = "https://" + fallbackRoot + "/app-ads.txt";
                HttpFetchResult rootFetch = fetchText(rootUrl, true);
                if (rootFetch.statusCode == 200) {
                    effectiveDomain = fallbackRoot;
                    result.setDomain(effectiveDomain);
                    result.setAppAdsTxtUrl(rootUrl);
                    appAdsFetch = rootFetch;
                }
            }
        }

        result.setAppAdsTxtHttpStatus(appAdsFetch.statusCode);
        result.setAppAdsTxtReachable(appAdsFetch.statusCode == 200);
        if (appAdsFetch.error != null) {
            result.setErrorMessage(appAdsFetch.error);
        }

        Set<String> foundDomains = extractAuthorizedDomains(appAdsFetch.body);
        result.setFoundAdDomains(new ArrayList<String>(foundDomains));
        List<String> missingDomains = computeMissingDomains(expectedAdDomains, foundDomains);
        checkAdMobPublisherMatch(appAdsFetch.body, adMobAppId, missingDomains);
        result.setMissingAdDomains(missingDomains);

        HttpFetchResult robotsFetch = fetchText("https://" + effectiveDomain + "/robots.txt", true);
        if (robotsFetch.statusCode == 200 && robotsFetch.body != null) {
            result.setRobotsTxtBlockingAppAds(isRobotsBlockingAppAds(robotsFetch.body));
        }
        return result;
    }

    private String resolveFallbackRootDomain(String domain) {
        String[] labels = domain.split("\\.");
        if (labels.length < 3) {
            return null;
        }
        String secondLast = labels[labels.length - 2];
        boolean isTwoLevelTld = secondLast.length() <= 3
                && List.of("co", "com", "org", "net", "gov", "edu").contains(secondLast);
        if (isTwoLevelTld) {
            if (labels.length <= 3) {
                return null;
            }
            return labels[labels.length - 3] + "." + secondLast + "." + labels[labels.length - 1];
        }
        return secondLast + "." + labels[labels.length - 1];
    }

    private static final String GOOGLE_IAB_TAG_ID = "f08c47fec0942fa0";

    private void checkAdMobPublisherMatch(String appAdsBody, String adMobAppId, List<String> missingDomains) {
        if (appAdsBody == null || appAdsBody.isBlank() || adMobAppId == null || adMobAppId.isBlank()) {
            return;
        }
        String trimmed = adMobAppId.trim();
        if (!trimmed.startsWith("ca-app-pub-") || !trimmed.contains("~")) {
            return;
        }
        String pubId = "pub-" + trimmed.substring("ca-app-pub-".length(), trimmed.indexOf('~'));
        String lowerBody = appAdsBody.toLowerCase(Locale.ROOT);
        boolean matched = false;
        for (String line : lowerBody.split("\\r?\\n")) {
            String clean = stripRobotsComment(line);
            if (!clean.startsWith("google.com")) {
                continue;
            }
            String[] fields = clean.split(",");
            if (fields.length < 3 || !isValidIabRelationship(fields[2])) {
                continue;
            }
            boolean pubOk = pubId.equalsIgnoreCase(fields[1].trim());
            boolean tagOk = fields.length < 4 || GOOGLE_IAB_TAG_ID.equalsIgnoreCase(fields[3].trim());
            if (pubOk && tagOk) {
                matched = true;
                break;
            }
        }
        if (!matched && !missingDomains.contains("google.com")) {
            missingDomains.add("google.com (" + pubId + " / TAG ID mismatch)");
        }
    }

    private boolean isValidIabRelationship(String rawRel) {
        if (rawRel == null) {
            return false;
        }
        String rel = rawRel.trim().toUpperCase(Locale.ROOT);
        return "DIRECT".equals(rel) || "RESELLER".equals(rel);
    }

    /** 探测隐私政策页面 URL 是否采用 HTTPS 且公网可达，并核对正文是否披露了包内高敏第三方 SDK。 */
    public void probePrivacyPolicyUrl(
            String rawUrl, List<DetectedSdkVO> detectedSdks, AppAdsTxtProbeVO target) {
        probePrivacyPolicyUrl(rawUrl, detectedSdks, null, null, target);
    }

    /** 探测隐私政策页面 URL，核对第三方 SDK 披露及 DDA 11.4 开发者主体/邮箱一致性。 */
    public void probePrivacyPolicyUrl(
            String rawUrl,
            List<DetectedSdkVO> detectedSdks,
            String developerEntityName,
            String developerContactEmail,
            AppAdsTxtProbeVO target) {
        if (rawUrl == null || rawUrl.isBlank() || target == null) {
            return;
        }
        String trimmed = rawUrl.trim();
        target.setPrivacyPolicyUrl(trimmed);
        URI uri = parseSafeUri(trimmed);
        if (uri == null || uri.getHost() == null) {
            target.setPrivacyPolicyError("Invalid privacy policy URL format");
            return;
        }
        boolean isHttps = "https".equalsIgnoreCase(uri.getScheme());
        target.setPrivacyPolicyHttps(isHttps);
        if (!isHttps) {
            target.setPrivacyPolicyError("Privacy policy URL must use HTTPS");
            return;
        }
        if (!isPublicHostSafe(uri.getHost())) {
            target.setPrivacyPolicyError("Blocked non-public or unresolvable host (SSRF protection)");
            return;
        }
        HttpFetchResult fetch = fetchText(trimmed, true);
        target.setPrivacyPolicyHttpStatus(fetch.statusCode);
        boolean reachable = fetch.statusCode == 200;
        target.setPrivacyPolicyReachable(reachable);
        if (fetch.error != null) {
            target.setPrivacyPolicyError(fetch.error);
            return;
        }
        if (!reachable) {
            target.setPrivacyPolicyError("HTTP " + fetch.statusCode);
            return;
        }
        if (fetch.body != null) {
            applyPrivacyPolicyContentChecks(
                    fetch.body, detectedSdks, developerEntityName, developerContactEmail, target);
        }
    }

    private void applyPrivacyPolicyContentChecks(
            String htmlBody,
            List<DetectedSdkVO> detectedSdks,
            String developerEntityName,
            String developerContactEmail,
            AppAdsTxtProbeVO target) {
        if (!hasReadableText(htmlBody)) {
            return;
        }
        target.setPrivacyPolicyTextAvailable(true);
        if (detectedSdks != null && !detectedSdks.isEmpty()) {
            List<String> missingSdks = findUndisclosedSdksInPolicy(htmlBody, detectedSdks);
            target.setPrivacyPolicyMissingSdkMentions(missingSdks);
        }
        List<String> missingEntity = findMissingEntityInfoInPolicy(
                htmlBody, developerEntityName, developerContactEmail);
        target.setPrivacyPolicyMissingEntityInfo(missingEntity);
    }

    List<String> findMissingEntityInfoInPolicy(
            String htmlBody, String developerEntityName, String developerContactEmail) {
        if (htmlBody == null || htmlBody.isBlank()) {
            return Collections.emptyList();
        }
        boolean hasEntity = developerEntityName != null && !developerEntityName.isBlank();
        boolean hasEmail = developerContactEmail != null && !developerContactEmail.isBlank();
        if (!hasEntity && !hasEmail) {
            return Collections.emptyList();
        }
        String plainText = extractPlainText(htmlBody);
        if (isLikelySpaShellOrBlocked(htmlBody, plainText)) {
            return Collections.emptyList();
        }
        String plainLower = plainText.toLowerCase(Locale.ROOT);
        List<String> missing = new ArrayList<String>();
        if (hasEntity && !plainLower.contains(developerEntityName.trim().toLowerCase(Locale.ROOT))) {
            missing.add("entity:" + developerEntityName.trim());
        }
        if (hasEmail && !plainLower.contains(developerContactEmail.trim().toLowerCase(Locale.ROOT))) {
            missing.add("email:" + developerContactEmail.trim());
        }
        return missing;
    }

    /** 探测广告投放落地页 URL：检测 HTTPS、HTTP 200、重定向跳数、跨主域跳转（Cloaking 风险）及必备条款。 */
    public void probeAdLandingPage(String rawUrl, AppAdsTxtProbeVO target) {
        if (rawUrl == null || rawUrl.isBlank() || target == null) {
            return;
        }
        String trimmed = rawUrl.trim();
        target.setAdLandingPageUrl(trimmed);
        URI uri = parseSafeUri(trimmed);
        if (uri == null || uri.getHost() == null) {
            target.setAdLandingPageError("Invalid ad landing page URL format");
            return;
        }
        boolean isHttps = "https".equalsIgnoreCase(uri.getScheme());
        target.setAdLandingPageHttps(isHttps);
        if (!isHttps) {
            target.setAdLandingPageError("Ad landing page URL must use HTTPS");
            return;
        }
        if (!isPublicHostSafe(uri.getHost())) {
            target.setAdLandingPageError("Blocked non-public or unresolvable host (SSRF protection)");
            return;
        }
        HttpFetchResult fetch = fetchText(trimmed, true);
        applyLandingPageOutcome(uri.getHost(), fetch, target);
    }

    /** 探测 App Store 必填 Support URL（Guideline 1.5）是否使用 HTTPS 且返回 HTTP 200。 */
    public void probeSupportUrl(String rawUrl, AppAdsTxtProbeVO target) {
        if (rawUrl == null || rawUrl.isBlank() || target == null) {
            return;
        }
        String trimmed = rawUrl.trim();
        target.setSupportUrl(trimmed);
        URI uri = parseSafeUri(trimmed);
        if (uri == null || uri.getHost() == null) {
            target.setSupportUrlError("Invalid support URL format");
            return;
        }
        boolean isHttps = "https".equalsIgnoreCase(uri.getScheme());
        target.setSupportUrlHttps(isHttps);
        if (!isHttps) {
            target.setSupportUrlError("Support URL must use HTTPS");
            return;
        }
        if (!isPublicHostSafe(uri.getHost())) {
            target.setSupportUrlError("Blocked non-public or unresolvable host (SSRF protection)");
            return;
        }
        HttpFetchResult fetch = fetchText(trimmed, true);
        target.setSupportUrlHttpStatus(fetch.statusCode);
        boolean reachable = fetch.statusCode == 200;
        target.setSupportUrlReachable(reachable);
        if (fetch.error != null) {
            target.setSupportUrlError(fetch.error);
        } else if (!reachable) {
            target.setSupportUrlError("HTTP " + fetch.statusCode);
        }
    }

    private void applyLandingPageOutcome(
            String initialHost, HttpFetchResult fetch, AppAdsTxtProbeVO target) {
        target.setAdLandingPageHttpStatus(fetch.statusCode);
        target.setAdLandingPageRedirectCount(fetch.redirectCount);
        target.setAdLandingPageFinalUrl(fetch.finalUrl);
        target.setAdLandingPageCrossDomainRedirect(isCrossRootDomainRedirect(initialHost, fetch.finalUrl));
        boolean reachable = fetch.statusCode == 200;
        target.setAdLandingPageReachable(reachable);
        if (fetch.error != null) {
            target.setAdLandingPageError(fetch.error);
            return;
        }
        if (!reachable) {
            target.setAdLandingPageError("HTTP " + fetch.statusCode);
            return;
        }
        if (hasReadableText(fetch.body)) {
            target.setAdLandingPageTextAvailable(true);
            List<String> missingElements = findMissingLandingPageElements(fetch.body);
            target.setAdLandingPageMissingElements(missingElements);
        }
    }

    boolean isCrossRootDomainRedirect(String initialHost, String finalUrl) {
        if (initialHost == null || finalUrl == null || finalUrl.isBlank()) {
            return false;
        }
        URI finalUri = parseSafeUri(finalUrl);
        if (finalUri == null || finalUri.getHost() == null) {
            return false;
        }
        String startRoot = resolveRegistrableRoot(initialHost.toLowerCase(Locale.ROOT));
        String endRoot = resolveRegistrableRoot(finalUri.getHost().toLowerCase(Locale.ROOT));
        return !startRoot.equals(endRoot);
    }

    private String resolveRegistrableRoot(String host) {
        String fallback = resolveFallbackRootDomain(host);
        return fallback != null ? fallback : host;
    }

    List<String> findMissingLandingPageElements(String htmlBody) {
        if (htmlBody == null || htmlBody.isBlank()) {
            return Collections.emptyList();
        }
        String plainText = extractPlainText(htmlBody);
        if (isLikelySpaShellOrBlocked(htmlBody, plainText)) {
            return Collections.emptyList();
        }
        String lower = plainText.toLowerCase(Locale.ROOT);
        List<String> missing = new ArrayList<String>();
        boolean hasPrivacy = lower.contains("privacy") || lower.contains("隐私");
        if (!hasPrivacy) {
            missing.add("privacy_policy");
        }
        boolean hasContact = lower.contains("contact") || lower.contains("support")
                || lower.contains("email") || lower.contains("@") || lower.contains("联系");
        if (!hasContact) {
            missing.add("contact_info");
        }
        return missing;
    }

    private String extractPlainText(String htmlBody) {
        String withoutScripts = htmlBody.replaceAll("(?is)<(script|style)[^>]*>.*?</\\1>", " ");
        return withoutScripts.replaceAll("(?is)<[^>]+>", " ").replaceAll("\\s+", " ").trim();
    }

    private static final int SPA_SHELL_TEXT_THRESHOLD = 200;

    private static final Map<String, List<String>> SDK_POLICY_KEYWORDS = buildSdkPolicyKeywords();

    private static Map<String, List<String>> buildSdkPolicyKeywords() {
        Map<String, List<String>> map = new LinkedHashMap<String, List<String>>();
        map.put("admob", List.of("admob", "google ads", "google mobile ads", "谷歌广告"));
        map.put("firebase", List.of("firebase", "google analytics", "谷歌分析"));
        map.put("gemini", List.of("gemini", "vertex ai", "google ai"));
        map.put("google_signin", List.of("google sign-in", "google account", "google oauth", "谷歌登录"));
        map.put("facebook", List.of("meta", "facebook", "脸书"));
        map.put("meta", List.of("meta", "facebook", "脸书"));
        map.put("pangle", List.of("pangle", "tiktok", "bytedance", "穿山甲", "字节跳动", "巨量引擎"));
        map.put("applovin", List.of("applovin"));
        map.put("unity", List.of("unity", "unity ads"));
        map.put("stripe", List.of("stripe"));
        map.put("appsflyer", List.of("appsflyer"));
        map.put("adjust", List.of("adjust"));
        map.put("openai", List.of("openai", "chatgpt"));
        map.put("anthropic", List.of("anthropic", "claude"));
        map.put("wechat", List.of("wechat", "weixin", "tencent", "微信", "腾讯"));
        map.put("alipay", List.of("alipay", "ant group", "支付宝", "蚂蚁"));
        map.put("bugly", List.of("bugly", "tencent", "腾讯"));
        map.put("huawei", List.of("huawei", "hms", "华为"));
        map.put("kwai", List.of("kwai", "kuaishou", "快手"));
        map.put("mintegral", List.of("mintegral", "mobvista", "汇量"));
        map.put("sentry", List.of("sentry"));
        map.put("revenuecat", List.of("revenuecat"));
        return Collections.unmodifiableMap(map);
    }

    private List<String> findUndisclosedSdksInPolicy(String htmlBody, List<DetectedSdkVO> detectedSdks) {
        String plainText = extractPlainText(htmlBody);
        if (isLikelySpaShellOrBlocked(htmlBody, plainText)) {
            log.debug("Skip privacy policy SDK keyword match for likely SPA/JS-rendered shell (textLen={})",
                    plainText.length());
            return Collections.emptyList();
        }
        String plainLower = plainText.toLowerCase(Locale.ROOT);
        List<String> missing = new ArrayList<String>();
        for (DetectedSdkVO sdk : detectedSdks) {
            if (isExemptFromPolicyMention(sdk.getSdkCategory())) {
                continue;
            }
            if (!isSdkMentionedInPolicy(plainLower, sdk)) {
                missing.add(sdk.getSdkName());
            }
        }
        return missing;
    }

    boolean hasReadableText(String html) {
        if (html == null || html.isBlank()) {
            return false;
        }
        String text = extractPlainText(html);
        return !text.isBlank() && !isLikelySpaShellOrBlocked(html, text);
    }

    private boolean isLikelySpaShellOrBlocked(String htmlBody, String plainText) {
        if (plainText.length() >= SPA_SHELL_TEXT_THRESHOLD) {
            return false;
        }
        String lowerHtml = htmlBody.toLowerCase(Locale.ROOT);
        return lowerHtml.contains("id=\"root\"")
                || lowerHtml.contains("id=\"app\"")
                || lowerHtml.contains("__next_data__")
                || lowerHtml.contains("enable javascript")
                || lowerHtml.contains("just a moment");
    }

    private boolean isExemptFromPolicyMention(String category) {
        return SdkCatalogCode.APPLE_COMPONENT.equals(category) || "CMP".equalsIgnoreCase(category) || "OFFICIAL_IAP".equalsIgnoreCase(category);
    }

    private boolean isSdkMentionedInPolicy(String plainLower, DetectedSdkVO sdk) {
        List<String> keywords = resolveSdkPolicyKeywords(sdk);
        for (String kw : keywords) {
            if (plainLower.contains(kw)) {
                return true;
            }
        }
        return false;
    }

    private List<String> resolveSdkPolicyKeywords(DetectedSdkVO sdk) {
        String code = sdk.getSdkCode().toLowerCase(Locale.ROOT);
        for (Map.Entry<String, List<String>> entry : SDK_POLICY_KEYWORDS.entrySet()) {
            if (code.contains(entry.getKey())) {
                return entry.getValue();
            }
        }
        String firstWord = sdk.getSdkName().split("[\\s(/]")[0].toLowerCase(Locale.ROOT);
        return firstWord.length() >= 3 ? List.of(firstWord) : List.of(code);
    }

    /** 探测 iOS Universal Links (apple-app-site-association) 或 Android App Links (assetlinks.json)。 */
    public void probeDeepLinkWellKnown(
            String rawDomain, String platform, String appIdentifier, AppAdsTxtProbeVO target) {
        String domain = normalizeDomain(rawDomain);
        if (domain == null || !VALID_DOMAIN_PATTERN.matcher(domain).matches() || target == null) {
            return;
        }
        String path = "ios".equalsIgnoreCase(platform)
                ? "/.well-known/apple-app-site-association"
                : "/.well-known/assetlinks.json";
        String wellKnownUrl = "https://" + domain + path;
        target.setDeepLinkWellKnownUrl(wellKnownUrl);
        if (!isPublicHostSafe(domain)) {
            target.setDeepLinkError("Blocked non-public host (SSRF protection)");
            return;
        }
        HttpFetchResult fetch = fetchText(wellKnownUrl, false);
        boolean ok = fetch.statusCode == 200 && fetch.body != null && !fetch.body.isBlank();
        target.setDeepLinkHttpStatus(fetch.statusCode);
        target.setDeepLinkReachable(ok);
        if (!ok) {
            target.setDeepLinkError(fetch.error != null ? fetch.error : "HTTP " + fetch.statusCode);
            return;
        }
        boolean matched = appIdentifier != null && !appIdentifier.isBlank()
                && fetch.body.contains(appIdentifier.trim());
        target.setDeepLinkAppIdMatched(matched);
        if (!matched) {
            target.setDeepLinkError("App identifier not found in well-known file");
        }
    }

    private URI parseSafeUri(String rawUrl) {
        try {
            return URI.create(rawUrl);
        } catch (Exception ex) {
            return null;
        }
    }

    private String normalizeDomain(String rawDomain) {
        if (rawDomain == null || rawDomain.isBlank()) {
            return null;
        }
        String trimmed = rawDomain.trim().toLowerCase(Locale.ROOT);
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            try {
                String host = URI.create(trimmed).getHost();
                return host == null ? null : host.toLowerCase(Locale.ROOT);
            } catch (Exception ex) {
                return null;
            }
        }
        int slashIdx = trimmed.indexOf('/');
        return slashIdx > 0 ? trimmed.substring(0, slashIdx) : trimmed;
    }

    private boolean isPublicHostSafe(String host) {
        try {
            InetAddress[] addresses = InetAddress.getAllByName(host);
            if (addresses.length == 0) {
                return false;
            }
            for (InetAddress address : addresses) {
                if (address.isAnyLocalAddress()
                        || address.isLoopbackAddress()
                        || address.isLinkLocalAddress()
                        || address.isSiteLocalAddress()
                        || address.isMulticastAddress()) {
                    return false;
                }
            }
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    private static final int MAX_REDIRECTS = 3;

    private HttpFetchResult fetchText(String urlString, boolean followRedirects) {
        String currentUrl = urlString;
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            HttpURLConnection conn = null;
            try {
                URI uri = URI.create(currentUrl);
                String scheme = uri.getScheme();
                if (!"https".equalsIgnoreCase(scheme) && !"http".equalsIgnoreCase(scheme)) {
                    return new HttpFetchResult(0, null, "Unsupported redirect scheme", hop, currentUrl);
                }
                if (hop > 0 && (uri.getHost() == null || !isPublicHostSafe(uri.getHost()))) {
                    return new HttpFetchResult(
                            0, null, "Blocked non-public redirect host (SSRF protection)", hop, currentUrl);
                }
                conn = (HttpURLConnection) uri.toURL().openConnection();
                conn.setRequestMethod("GET");
                conn.setInstanceFollowRedirects(false);
                conn.setConnectTimeout(properties.getConnectTimeoutMs());
                conn.setReadTimeout(properties.getReadTimeoutMs());
                conn.setRequestProperty("User-Agent", "ETD-Compliance-Prober/1.0");
                int status = conn.getResponseCode();
                if (followRedirects && isRedirectStatus(status)) {
                    String location = conn.getHeaderField("Location");
                    if (location == null || location.isBlank()) {
                        return new HttpFetchResult(
                                status, null, "Redirect missing Location header", hop, currentUrl);
                    }
                    currentUrl = uri.resolve(location.trim()).toString();
                    continue;
                }
                if (status != 200) {
                    return new HttpFetchResult(status, null, null, hop, currentUrl);
                }
                String body = readBoundedBody(conn.getInputStream());
                return new HttpFetchResult(status, body, null, hop, currentUrl);
            } catch (Exception ex) {
                log.debug("Domain probe failed for {}: {}", currentUrl, ex.getMessage());
                return new HttpFetchResult(0, null, ex.getMessage(), hop, currentUrl);
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        }
        return new HttpFetchResult(0, null, "Too many redirects", MAX_REDIRECTS + 1, currentUrl);
    }

    private boolean isRedirectStatus(int status) {
        return status == 301 || status == 302 || status == 303 || status == 307 || status == 308;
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

    Set<String> extractAuthorizedDomains(String body) {
        Set<String> domains = new LinkedHashSet<String>();
        if (body == null || body.isBlank()) {
            return domains;
        }
        String[] lines = body.split("\\r?\\n");
        for (String line : lines) {
            String trimmed = stripRobotsComment(line);
            if (trimmed.isEmpty()) {
                continue;
            }
            String[] fields = trimmed.split(",");
            if (fields.length >= 3 && isValidIabRelationship(fields[2])) {
                domains.add(fields[0].trim().toLowerCase(Locale.ROOT));
            }
        }
        return domains;
    }

    private List<String> computeMissingDomains(List<String> expected, Set<String> found) {
        List<String> missing = new ArrayList<String>();
        if (expected == null || expected.isEmpty()) {
            return missing;
        }
        for (String domain : expected) {
            if (domain == null || domain.isBlank()) {
                continue;
            }
            String lower = domain.trim().toLowerCase(Locale.ROOT);
            if (!found.contains(lower) && !missing.contains(lower)) {
                missing.add(lower);
            }
        }
        return missing;
    }

    boolean isRobotsBlockingAppAds(String robotsBody) {
        boolean wildcardSection = false;
        int longestDisallow = -1;
        int longestAllow = -1;
        String targetPath = "/app-ads.txt";
        for (String rawLine : robotsBody.split("\\r?\\n")) {
            String line = stripRobotsComment(rawLine).toLowerCase(Locale.ROOT);
            if (line.startsWith("user-agent:")) {
                String agent = line.substring("user-agent:".length()).trim();
                wildcardSection = "*".equals(agent) || agent.contains("googlebot");
            } else if (wildcardSection && line.startsWith("disallow:")) {
                String path = line.substring("disallow:".length()).trim();
                if (!path.isEmpty() && targetPath.startsWith(path)) {
                    longestDisallow = Math.max(longestDisallow, path.length());
                }
            } else if (wildcardSection && line.startsWith("allow:")) {
                String path = line.substring("allow:".length()).trim();
                if (!path.isEmpty() && targetPath.startsWith(path)) {
                    longestAllow = Math.max(longestAllow, path.length());
                }
            }
        }
        return longestDisallow > longestAllow;
    }

    private String stripRobotsComment(String rawLine) {
        int hashIdx = rawLine.indexOf('#');
        String cleaned = hashIdx >= 0 ? rawLine.substring(0, hashIdx) : rawLine;
        return cleaned.trim();
    }

    private static final class HttpFetchResult {
        private final int statusCode;
        private final String body;
        private final String error;
        private final int redirectCount;
        private final String finalUrl;

        private HttpFetchResult(int statusCode, String body, String error, int redirectCount, String finalUrl) {
            this.statusCode = statusCode;
            this.body = body;
            this.error = error;
            this.redirectCount = redirectCount;
            this.finalUrl = finalUrl;
        }
    }
}
