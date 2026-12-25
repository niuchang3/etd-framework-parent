package org.etd.compliance.engine.evaluator;

import static org.etd.compliance.engine.evaluator.RuleConditions.containsMarket;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.core.CheckReason;
import org.etd.compliance.engine.model.ScanFacts;

/** 支付渠道与传输配置。每个枚举项绑定一个目录类型，独立给出判断和证据引用。 */
@RequiredArgsConstructor
public enum PaymentEvaluator implements RuleEvaluator {

    REGIONAL_EXTERNAL_PAYMENT(ComplianceEngineConstant.EVAL_REGIONAL_EXTERNAL_PAYMENT) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            ScanFacts request = context.facts();
            List<String> markets = request.getTargetMarkets();
            if (markets == null || markets.isEmpty()) {
                return context.decide(CheckReason.MARKETS);
            }
            boolean hasEea = containsMarket(markets, "EEA");
            boolean hasKr = containsMarket(markets, "KR");
            boolean hasUs = containsMarket(markets, "US");
            if (ComplianceEngineConstant.PLATFORM_IOS.equalsIgnoreCase(request.getPlatform()) && (hasEea || hasUs)) {
                List<String> ents = request.getEntitlements();
                boolean hasLinkEnt = ents != null && (ents.contains("com.apple.developer.storekit.external-purchase-link")
                        || ents.contains("com.apple.developer.storekit.external-purchase"));
                if (!hasLinkEnt) {
                    Map<String, String> params = new HashMap<>();
                    params.put("region", hasEea ? "EEA (iOS DMA)" : "US (Apple Storefront External Link)");
                    params.put("requirement", "com.apple.developer.storekit.external-purchase-link entitlement");
                    return context.violation(params);
                }
            }
            if (ComplianceEngineConstant.PLATFORM_ANDROID.equalsIgnoreCase(request.getPlatform())
                    && (hasEea || hasKr || hasUs)
                    && !Boolean.TRUE.equals(request.getHasGoogleExternalBillingDeclared())) {
                Map<String, String> params = new HashMap<>();
                params.put("region", selectAndroidRegion(hasEea, hasKr));
                params.put("requirement", "Google Play User Choice Billing / External Transaction API declaration");
                return context.violation(params);
            }
            return context.verifyCompleteness(request.getRawDependencies() != null);
        }
    },

    PCI_DSS_TRANSPORT(ComplianceEngineConstant.EVAL_PCI_DSS_TRANSPORT) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            ScanFacts request = context.facts();
            List<String> issues = new ArrayList<>();
            if (Boolean.TRUE.equals(request.getUsesCleartextTraffic())) {
                issues.add("android:usesCleartextTraffic=true");
            }
            if (Boolean.TRUE.equals(request.getAtsAllowsArbitraryLoads())) {
                issues.add("NSAllowsArbitraryLoads=true");
            }
            if (Boolean.TRUE.equals(request.getDebuggable())) {
                issues.add("android:debuggable=true");
            }
            if (request.getAsiSecurityFindings() != null) {
                for (String finding : request.getAsiSecurityFindings()) {
                    if (finding != null && (finding.contains("SSL") || finding.contains("HostnameVerifier"))) {
                        issues.add(finding);
                    }
                }
            }
            if (issues.isEmpty()) {
                boolean transportKnown = request.getUsesCleartextTraffic() != null || request.getAtsAllowsArbitraryLoads() != null;
                return context.verifyCompleteness(transportKnown && request.getDebuggable() != null
                        && request.getAsiSecurityFindings() != null && request.getRawDependencies() != null);
            }
            Map<String, String> params = new HashMap<>();
            params.put("pciIssues", String.join("; ", issues));
            return context.violation(params);
        }
    };

    /** 规则目录使用的显式类型编码。 */
    @Getter
    private final String type;

    /** 同时选择多个市场时沿用规则报告的区域展示顺序。 */
    private static String selectAndroidRegion(boolean hasEea, boolean hasKr) {
        if (hasEea) {
            return "EEA";
        }
        return hasKr ? "KR" : "US";
    }
}
