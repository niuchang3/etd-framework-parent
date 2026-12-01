package org.etd.compliance.engine.core;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.etd.compliance.engine.config.ComplianceProbeProperties;
import org.etd.compliance.engine.controller.vo.AppAdsTxtProbeVO;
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
        AppAdsTxtProbeVO result = new AppAdsTxtProbeVO();
        String domain = normalizeDomain(rawDomain);
        result.setDomain(domain);
        if (domain == null || !VALID_DOMAIN_PATTERN.matcher(domain).matches()) {
            result.setErrorMessage("Invalid developer domain format");
            return result;
        }
        String appAdsUrl = "https://" + domain + "/app-ads.txt";
        result.setAppAdsTxtUrl(appAdsUrl);

        if (!isPublicHostSafe(domain)) {
            result.setErrorMessage("Blocked non-public or unresolvable host (SSRF protection)");
            return result;
        }

        HttpFetchResult appAdsFetch = fetchText(appAdsUrl);
        result.setAppAdsTxtHttpStatus(appAdsFetch.statusCode);
        result.setAppAdsTxtReachable(appAdsFetch.statusCode == 200);
        if (appAdsFetch.error != null) {
            result.setErrorMessage(appAdsFetch.error);
        }

        Set<String> foundDomains = extractAuthorizedDomains(appAdsFetch.body);
        result.setFoundAdDomains(new ArrayList<String>(foundDomains));
        result.setMissingAdDomains(computeMissingDomains(expectedAdDomains, foundDomains));

        HttpFetchResult robotsFetch = fetchText("https://" + domain + "/robots.txt");
        if (robotsFetch.statusCode == 200 && robotsFetch.body != null) {
            result.setRobotsTxtBlockingAppAds(isRobotsBlockingAppAds(robotsFetch.body));
        }
        return result;
    }

    /** 探测隐私政策页面 URL 是否采用 HTTPS 且公网可达（带 DNS SSRF 防护）。 */
    public void probePrivacyPolicyUrl(String rawUrl, AppAdsTxtProbeVO target) {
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
        HttpFetchResult fetch = fetchText(trimmed);
        target.setPrivacyPolicyHttpStatus(fetch.statusCode);
        boolean reachable = fetch.statusCode >= 200 && fetch.statusCode < 400;
        target.setPrivacyPolicyReachable(reachable);
        if (fetch.error != null) {
            target.setPrivacyPolicyError(fetch.error);
        } else if (!reachable) {
            target.setPrivacyPolicyError("HTTP " + fetch.statusCode);
        }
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
        HttpFetchResult fetch = fetchText(wellKnownUrl);
        boolean ok = fetch.statusCode == 200 && fetch.body != null && !fetch.body.isBlank();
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

    private HttpFetchResult fetchText(String urlString) {
        HttpURLConnection conn = null;
        try {
            URI uri = URI.create(urlString);
            conn = (HttpURLConnection) uri.toURL().openConnection();
            conn.setRequestMethod("GET");
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(properties.getConnectTimeoutMs());
            conn.setReadTimeout(properties.getReadTimeoutMs());
            conn.setRequestProperty("User-Agent", "ETD-Compliance-Prober/1.0");
            int status = conn.getResponseCode();
            if (status != 200) {
                return new HttpFetchResult(status, null, null);
            }
            String body = readBoundedBody(conn.getInputStream());
            return new HttpFetchResult(status, body, null);
        } catch (Exception ex) {
            log.debug("Domain probe failed for {}: {}", urlString, ex.getMessage());
            return new HttpFetchResult(0, null, ex.getMessage());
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

    private Set<String> extractAuthorizedDomains(String body) {
        Set<String> domains = new LinkedHashSet<String>();
        if (body == null || body.isBlank()) {
            return domains;
        }
        String[] lines = body.split("\\r?\\n");
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            String[] fields = trimmed.split(",");
            if (fields.length >= 3) {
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

    private boolean isRobotsBlockingAppAds(String robotsBody) {
        boolean wildcardSection = false;
        String[] lines = robotsBody.split("\\r?\\n");
        for (String rawLine : lines) {
            String line = rawLine.trim().toLowerCase(Locale.ROOT);
            if (line.startsWith("user-agent:")) {
                String agent = line.substring("user-agent:".length()).trim();
                wildcardSection = "*".equals(agent) || agent.contains("googlebot");
            } else if (wildcardSection && line.startsWith("disallow:")) {
                String path = line.substring("disallow:".length()).trim();
                if ("/".equals(path) || "/app-ads.txt".equals(path) || "/app-ads".equals(path)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static final class HttpFetchResult {
        private final int statusCode;
        private final String body;
        private final String error;

        private HttpFetchResult(int statusCode, String body, String error) {
            this.statusCode = statusCode;
            this.body = body;
            this.error = error;
        }
    }
}
