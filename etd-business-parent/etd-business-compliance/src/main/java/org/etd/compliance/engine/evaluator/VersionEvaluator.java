package org.etd.compliance.engine.evaluator;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.controller.vo.DetectedSdkVO;
import org.etd.compliance.engine.core.CheckReason;
import org.etd.compliance.engine.model.ScanFacts;

/** 构建平台和依赖版本。每个枚举项绑定一个目录类型，独立给出判断和证据引用。 */
@RequiredArgsConstructor
public enum VersionEvaluator implements RuleEvaluator {

    MIN_TARGET_SDK(ComplianceEngineConstant.EVAL_MIN_TARGET_SDK) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            JsonNode cond = context.rule().getCondition();
            ScanFacts request = context.facts();
            int minSdk = cond.path("minTargetSdk").asInt(36);
            Integer currentSdk = request.getTargetSdkVersion();
            if (currentSdk == null) {
                return context.decide(CheckReason.TARGET);
            }
            if (currentSdk >= minSdk) {
                return context.decide(CheckReason.VERIFIED);
            }
            Map<String, String> params = new HashMap<>();
            params.put("currentSdk", String.valueOf(currentSdk));
            params.put("minTargetSdk", String.valueOf(minSdk));
            return context.violation(params);
        }
    },

    MIN_SDK_VERSION(ComplianceEngineConstant.EVAL_MIN_SDK_VERSION) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            JsonNode cond = context.rule().getCondition();
            List<DetectedSdkVO> detectedSdks = context.sdks();
            String targetSdkCode = cond.path("sdkCode").asText("");
            List<String> outdated = new ArrayList<>();
            for (DetectedSdkVO sdk : detectedSdks) {
                if (!targetSdkCode.isEmpty() && !targetSdkCode.equalsIgnoreCase(sdk.getSdkCode())) {
                    continue;
                }
                if (Boolean.FALSE.equals(sdk.getVersionCompliant())) {
                    outdated.add(sdk.getSdkName() + " (" + sdk.getDetectedVersion()
                            + " < " + sdk.getMinCompliantVersion() + ")");
                }
            }
            if (outdated.isEmpty()) {
                return context.decide(sdkVersions(cond, context.facts(), detectedSdks));
            }
            Map<String, String> params = new HashMap<>();
            params.put("outdatedSdks", String.join(", ", outdated));
            return context.violation(params);
        }
    },

    MIN_IOS_SDK(ComplianceEngineConstant.EVAL_MIN_IOS_SDK) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            JsonNode cond = context.rule().getCondition();
            ScanFacts request = context.facts();
            String currentVersion = request.getIosBuildSdkVersion();
            if (currentVersion == null || currentVersion.isBlank()) {
                return context.decide(CheckReason.INPUT);
            }
            String minIosSdk = cond.path("minIosSdk").asText("26.0");
            if (compareMajorMinor(currentVersion, minIosSdk) >= 0) {
                return context.decide(CheckReason.VERIFIED);
            }
            Map<String, String> params = new HashMap<>();
            params.put("currentIosSdk", currentVersion.trim());
            params.put("minIosSdk", minIosSdk);
            return context.violation(params);
        }
    },

    MIN_IOS_OS_VERSION(ComplianceEngineConstant.EVAL_MIN_IOS_OS_VERSION) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            JsonNode cond = context.rule().getCondition();
            ScanFacts request = context.facts();
            String currentOs = request.getIosMinimumOsVersion();
            if (currentOs == null || currentOs.isBlank()) {
                return context.decide(CheckReason.INPUT);
            }
            String minOs = cond.path("minOsVersion").asText("15.0");
            if (compareMajorMinor(currentOs, minOs) >= 0) {
                return context.decide(CheckReason.VERIFIED);
            }
            Map<String, String> params = new HashMap<>();
            params.put("currentMinOs", currentOs.trim());
            params.put("requiredMinOs", minOs);
            return context.violation(params);
        }
    };

    /** 规则目录使用的显式类型编码。 */
    @Getter
    private final String type;

    private static int compareMajorMinor(String current, String required) {
        int[] cur = parseMajorMinor(current);
        int[] req = parseMajorMinor(required);
        if (cur[0] != req[0]) {
            return Integer.compare(cur[0], req[0]);
        }
        return Integer.compare(cur[1], req[1]);
    }

    private static int[] parseMajorMinor(String version) {
        String core = version.split("[-+]")[0];
        String digits = core.replaceAll("[^0-9.]", "");
        if (digits.isEmpty()) {
            return new int[] { 0, 0 };
        }
        String[] parts = digits.split("\\.");
        int major = parts.length > 0 ? parseIntSafe(parts[0]) : 0;
        int minor = parts.length > 1 ? parseIntSafe(parts[1]) : 0;
        return new int[] { major, minor };
    }

    private static int parseIntSafe(String token) {
        if (token == null || token.isEmpty()) {
            return 0;
        }
        try {
            return Integer.parseInt(token);
        } catch (NumberFormatException ex) {
            return Integer.MAX_VALUE;
        }
    }

    private static CheckReason sdkVersions(JsonNode cond, ScanFacts request, List<DetectedSdkVO> sdks) {
        String code = cond.path("sdkCode").asText();
        boolean matched = false;
        for (DetectedSdkVO sdk : sdks) {
            if (!code.isEmpty() && !code.equalsIgnoreCase(sdk.getSdkCode())) {
                continue;
            }
            matched = true;
            if (sdk.getVersionCompliant() == null) {
                return CheckReason.DEPENDENCIES;
            }
        }
        if (!matched) {
            return request.getRawDependencies() == null ? CheckReason.DEPENDENCIES : CheckReason.SCENARIO;
        }
        return CheckReason.VERIFIED;
    }
}
