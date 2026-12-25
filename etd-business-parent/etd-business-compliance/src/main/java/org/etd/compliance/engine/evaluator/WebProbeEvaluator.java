package org.etd.compliance.engine.evaluator;

import static org.etd.compliance.engine.evaluator.RuleConditions.isBlank;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.controller.vo.AppAdsTxtProbeVO;
import org.etd.compliance.engine.controller.vo.DetectedSdkVO;
import org.etd.compliance.engine.core.CheckReason;
import org.etd.compliance.engine.model.ScanFacts;

/** 已采集的网页、域名和深链探测结果。每个枚举项绑定一个目录类型，独立给出判断和证据引用。 */
@RequiredArgsConstructor
public enum WebProbeEvaluator implements RuleEvaluator {

    PRIVACY_POLICY_PROBE(ComplianceEngineConstant.EVAL_PRIVACY_POLICY_PROBE) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            ScanFacts request = context.facts();
            AppAdsTxtProbeVO probeResult = context.probe();
            String url = request.getPrivacyPolicyUrl();
            if (url == null || url.isBlank()) {
                return context.decide(CheckReason.URL);
            }
            String trimmed = url.trim();
            if (!trimmed.toLowerCase(Locale.ROOT).startsWith("https://")) {
                Map<String, String> params = new HashMap<>();
                params.put("privacyPolicyUrl", trimmed);
                params.put("reason", "must use HTTPS");
                return context.violation(params);
            }
            if (probeResult == null) {
                return context.decide(CheckReason.URL);
            }
            if (probeResult.isPrivacyPolicyReachable()) {
                return context.decide(CheckReason.VERIFIED);
            }
            Map<String, String> params = new HashMap<>();
            params.put("privacyPolicyUrl", trimmed);
            String reason = probeResult.getPrivacyPolicyError();
            params.put("reason", reason == null || reason.isBlank() ? "unreachable" : reason);
            return context.violation(params);
        }
    },

    PRIVACY_POLICY_SDK_CONSISTENCY(ComplianceEngineConstant.EVAL_PRIVACY_POLICY_SDK_CONSISTENCY) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            AppAdsTxtProbeVO probeResult = context.probe();
            if (probeResult == null || !probeResult.isPrivacyPolicyReachable()) {
                return context.decide(CheckReason.URL);
            }
            List<String> missing = probeResult.getPrivacyPolicyMissingSdkMentions();
            if (missing == null || missing.isEmpty()) {
                return context.decide(CheckReason.VERIFIED);
            }
            Map<String, String> params = new HashMap<>();
            params.put("undisclosedSdks", String.join(", ", missing));
            return context.violation(params);
        }
    },

    PRIVACY_ENTITY_CONSISTENCY(ComplianceEngineConstant.EVAL_PRIVACY_ENTITY_CONSISTENCY) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            AppAdsTxtProbeVO probeResult = context.probe();
            if (probeResult == null || !probeResult.isPrivacyPolicyReachable()) {
                return context.decide(CheckReason.URL);
            }
            List<String> missing = probeResult.getPrivacyPolicyMissingEntityInfo();
            if (missing == null || missing.isEmpty()) {
                return context.decide(CheckReason.VERIFIED);
            }
            Map<String, String> params = new HashMap<>();
            params.put("missingEntityInfo", String.join(", ", missing));
            return context.violation(params);
        }
    },

    AD_LANDING_PAGE_PROBE(ComplianceEngineConstant.EVAL_AD_LANDING_PAGE_PROBE) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            JsonNode cond = context.rule().getCondition();
            AppAdsTxtProbeVO probeResult = context.probe();
            if (probeResult == null) {
                return context.decide(CheckReason.URL);
            }
            int maxRedirects = cond.path("maxRedirects").asInt(2);
            List<String> issues = collectLandingIssues(probeResult, maxRedirects);
            if (issues.isEmpty()) {
                return context.verifyCompleteness(probeResult.isAdLandingPageTextAvailable());
            }
            Map<String, String> params = new HashMap<>();
            params.put("landingPageIssues", String.join("; ", issues));
            return context.violation(params);
        }
    },

    SUPPORT_URL_PROBE(ComplianceEngineConstant.EVAL_SUPPORT_URL_PROBE) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            AppAdsTxtProbeVO probeResult = context.probe();
            if (probeResult == null) {
                return context.decide(CheckReason.URL);
            }
            if (probeResult.isSupportUrlHttps() && probeResult.isSupportUrlReachable()) {
                return context.decide(CheckReason.VERIFIED);
            }
            String reason = !isBlank(probeResult.getSupportUrlError())
                    ? probeResult.getSupportUrlError()
                    : "HTTP " + probeResult.getSupportUrlHttpStatus();
            Map<String, String> params = new HashMap<>();
            params.put("supportUrlError", reason);
            return context.violation(params);
        }
    },

    DEEP_LINK_PROBE(ComplianceEngineConstant.EVAL_DEEP_LINK_PROBE) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            AppAdsTxtProbeVO probeResult = context.probe();
            if (probeResult == null) {
                return context.decide(CheckReason.URL);
            }
            if (probeResult.isDeepLinkReachable() && probeResult.isDeepLinkAppIdMatched()) {
                return context.decide(CheckReason.VERIFIED);
            }
            Map<String, String> params = new HashMap<>();
            params.put("wellKnownUrl", probeResult.getDeepLinkWellKnownUrl() == null ? "" : probeResult.getDeepLinkWellKnownUrl());
            String err = probeResult.getDeepLinkError();
            params.put("reason", err == null || err.isBlank() ? "unreachable or app ID mismatch" : err);
            return context.violation(params);
        }
    },

    APP_ADS_TXT_CROSS_CHECK(ComplianceEngineConstant.EVAL_APP_ADS_TXT_CROSS_CHECK) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            List<DetectedSdkVO> detectedSdks = context.sdks();
            AppAdsTxtProbeVO probeResult = context.probe();
            List<String> requiredDomains = collectRequiredAdDomains(detectedSdks);
            if (requiredDomains.isEmpty()) {
                return context.decide(CheckReason.VERIFIED);
            }
            boolean hasMissing = !probeResult.isAppAdsTxtReachable()
                    || !probeResult.getMissingAdDomains().isEmpty()
                    || probeResult.isRobotsTxtBlockingAppAds();
            if (!hasMissing) {
                return context.decide(CheckReason.VERIFIED);
            }
            List<String> missing = probeResult.getMissingAdDomains().isEmpty()
                    ? requiredDomains : probeResult.getMissingAdDomains();
            Map<String, String> params = new HashMap<>();
            params.put("domain", probeResult.getDomain() == null ? "yourdomain.com" : probeResult.getDomain());
            params.put("missingDomains", String.join(", ", missing));
            return context.violation(params);
        }
    };

    /** 规则目录使用的显式类型编码。 */
    @Getter
    private final String type;

    /** 分别保留落地页可达性、重定向与内容线索。 */
    private static List<String> collectLandingIssues(AppAdsTxtProbeVO probeResult, int maxRedirects) {
        List<String> issues = new ArrayList<>();
        if (!probeResult.isAdLandingPageHttps()) {
            issues.add("non-HTTPS landing page");
        }
        if (!probeResult.isAdLandingPageReachable()) {
            String err = !isBlank(probeResult.getAdLandingPageError())
                    ? probeResult.getAdLandingPageError()
                    : "HTTP " + probeResult.getAdLandingPageHttpStatus();
            issues.add("unreachable (" + err + ")");
        }
        if (probeResult.isAdLandingPageCrossDomainRedirect()) {
            issues.add("cross-domain redirect to " + probeResult.getAdLandingPageFinalUrl());
        }
        if (probeResult.getAdLandingPageRedirectCount() > maxRedirects) {
            issues.add("excessive redirects (" + probeResult.getAdLandingPageRedirectCount() + ")");
        }
        List<String> missingElements = probeResult.getAdLandingPageMissingElements();
        if (missingElements != null && !missingElements.isEmpty()) {
            issues.add("missing required disclosures: " + String.join(", ", missingElements));
        }
        return issues;
    }

    private static List<String> collectRequiredAdDomains(List<DetectedSdkVO> sdks) {
        Set<String> domains = new LinkedHashSet<>();
        for (DetectedSdkVO sdk : sdks) {
            if (sdk.getAppAdsTxtDomain() != null && !sdk.getAppAdsTxtDomain().isBlank()) {
                domains.add(sdk.getAppAdsTxtDomain());
            }
        }
        return new ArrayList<String>(domains);
    }
}
