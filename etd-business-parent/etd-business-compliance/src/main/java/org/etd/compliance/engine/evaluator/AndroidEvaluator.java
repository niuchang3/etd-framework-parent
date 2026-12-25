package org.etd.compliance.engine.evaluator;

import static org.etd.compliance.engine.evaluator.RuleConditions.hasPermission;
import static org.etd.compliance.engine.evaluator.RuleConditions.hasSdkCode;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.controller.vo.DetectedSdkVO;
import org.etd.compliance.engine.core.CheckReason;
import org.etd.compliance.engine.model.ScanFacts;

/** Android 权限、前台服务与设备适配。每个枚举项绑定一个目录类型，独立给出判断和证据引用。 */
@RequiredArgsConstructor
public enum AndroidEvaluator implements RuleEvaluator {

    ANDROID_FGS_MATCH(ComplianceEngineConstant.EVAL_ANDROID_FGS_MATCH) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            ScanFacts request = context.facts();
            if (!hasPermission(request, "android.permission.FOREGROUND_SERVICE")) {
                return context.verifyCompleteness(request.getHasServiceMissingFgsType() != null);
            }
            List<String> declaredTypes = request.getForegroundServiceTypes();
            boolean hasFgsType = declaredTypes != null && !declaredTypes.isEmpty();
            boolean missingFgsType = !hasFgsType || Boolean.TRUE.equals(request.getHasServiceMissingFgsType());
            List<String> missingPerms = findMissingGranularFgsPermissions(request, declaredTypes);
            boolean hasAnyGranularPerm = hasAnyGranularFgsPermission(request);

            if (!missingFgsType && hasAnyGranularPerm && missingPerms.isEmpty()) {
                return context.verifyCompleteness(request.getHasServiceMissingFgsType() != null);
            }
            List<String> reasons = new ArrayList<>();
            if (missingFgsType) {
                reasons.add("missing android:foregroundServiceType on <service>");
            }
            if (!missingPerms.isEmpty()) {
                reasons.add("missing matching granular permissions: " + String.join(", ", missingPerms));
            } else if (!hasAnyGranularPerm) {
                reasons.add("missing granular android.permission.FOREGROUND_SERVICE_*");
            }
            Map<String, String> params = new HashMap<>();
            params.put("fgsIssues", String.join("; ", reasons));
            return context.violation(params);
        }
    },

    ANDROID_SAFETYNET(ComplianceEngineConstant.EVAL_ANDROID_SAFETYNET) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            ScanFacts request = context.facts();
            if (!Boolean.TRUE.equals(request.getUsesDeprecatedSafetyNet())) {
                return context.verifyCompleteness(request.getUsesDeprecatedSafetyNet() != null);
            }
            Map<String, String> params = new HashMap<>();
            params.put("detail", "SafetyNet Attestation API detected");
            return context.violation(params);
        }
    },

    ANDROID_EDGE_LARGE_SCREEN(ComplianceEngineConstant.EVAL_ANDROID_EDGE_LARGE_SCREEN) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            ScanFacts request = context.facts();
            if (!Boolean.TRUE.equals(request.getLocksOrientationOrNonResizable())) {
                return context.verifyCompleteness(request.getLocksOrientationOrNonResizable() != null);
            }
            Map<String, String> params = new HashMap<>();
            params.put("detail", "resizeableActivity=false or locked screenOrientation");
            return context.violation(params);
        }
    },

    FORBIDDEN_PERMISSION(ComplianceEngineConstant.EVAL_FORBIDDEN_PERMISSION) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            JsonNode cond = context.rule().getCondition();
            ScanFacts request = context.facts();
            List<String> declared = request.getPermissions();
            if (declared == null || declared.isEmpty()) {
                return context.verifyCompleteness(request.getPermissions() != null);
            }
            List<String> matched = new ArrayList<>();
            for (JsonNode permNode : cond.path("permissions")) {
                String target = permNode.asText();
                for (String p : declared) {
                    if (target.equalsIgnoreCase(p)) {
                        matched.add(p);
                    }
                }
            }
            if (matched.isEmpty()) {
                return context.verifyCompleteness(request.getPermissions() != null);
            }
            Map<String, String> params = new HashMap<>();
            params.put("matchedPermissions", String.join(", ", matched));
            return context.violation(params);
        }
    },

    PUSH_NOTIFICATION_PERM(ComplianceEngineConstant.EVAL_PUSH_NOTIFICATION_PERM) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            ScanFacts request = context.facts();
            List<DetectedSdkVO> detectedSdks = context.sdks();
            boolean hasPushSdk = hasSdkCode(detectedSdks, "firebase_messaging")
                    || hasSdkCode(detectedSdks, "onesignal_sdk")
                    || hasSdkCode(detectedSdks, "braze_sdk");
            if (!hasPushSdk) {
                return context.verifyCompleteness(request.getRawDependencies() != null);
            }
            if (hasPermission(request, "android.permission.POST_NOTIFICATIONS")) {
                return context.verifyCompleteness(request.getRawDependencies() != null);
            }
            Map<String, String> params = new HashMap<>();
            params.put("detail", "Push SDK detected without android.permission.POST_NOTIFICATIONS");
            return context.violation(params);
        }
    },

    AAB_BASE_SIZE_LIMIT(ComplianceEngineConstant.EVAL_AAB_BASE_SIZE_LIMIT) {
        @Override
        public RuleDecision evaluate(RuleContext context) {
            JsonNode cond = context.rule().getCondition();
            ScanFacts request = context.facts();
            Long bytes = request.getBaseModuleDownloadBytes();
            if (bytes == null || bytes <= 0L) {
                return context.decide(CheckReason.INPUT);
            }
            long maxMb = cond.required("maxBaseSizeMb").longValue();
            if (bytes <= maxMb * BYTES_PER_MB) {
                return context.decide(CheckReason.VERIFIED);
            }
            Map<String, String> params = new HashMap<>();
            BigDecimal unit = BigDecimal.valueOf(BYTES_PER_MB);
            String sizeMb = BigDecimal.valueOf(bytes).divide(unit).toPlainString();
            params.put("currentSizeMb", sizeMb);
            params.put("maxSizeMb", String.valueOf(maxMb));
            return context.violation(params);
        }
    };

    /** 规则目录使用的显式类型编码。 */
    @Getter
    private final String type;
    private static final long BYTES_PER_MB = 1024L * 1024L;

    /** 前台服务类型对应的权限声明。 */
    private static final Map<String, String> FGS_TYPE_TO_PERMISSION = buildFgsTypePermissionMap();

    private static Map<String, String> buildFgsTypePermissionMap() {
        Map<String, String> map = new HashMap<>();
        map.put("camera", "android.permission.FOREGROUND_SERVICE_CAMERA");
        map.put("connecteddevice", "android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE");
        map.put("datasync", "android.permission.FOREGROUND_SERVICE_DATA_SYNC");
        map.put("health", "android.permission.FOREGROUND_SERVICE_HEALTH");
        map.put("location", "android.permission.FOREGROUND_SERVICE_LOCATION");
        map.put("mediaplayback", "android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK");
        map.put("mediaprojection", "android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION");
        map.put("microphone", "android.permission.FOREGROUND_SERVICE_MICROPHONE");
        map.put("phonecall", "android.permission.FOREGROUND_SERVICE_PHONE_CALL");
        map.put("remotemessaging", "android.permission.FOREGROUND_SERVICE_REMOTE_MESSAGING");
        map.put("specialuse", "android.permission.FOREGROUND_SERVICE_SPECIAL_USE");
        map.put("systemexempted", "android.permission.FOREGROUND_SERVICE_SYSTEM_EXEMPTED");
        return Collections.unmodifiableMap(map);
    }

    private static boolean hasAnyGranularFgsPermission(ScanFacts request) {
        if (request.getPermissions() == null) {
            return false;
        }
        for (String perm : request.getPermissions()) {
            if (perm != null && perm.startsWith("android.permission.FOREGROUND_SERVICE_")) {
                return true;
            }
        }
        return false;
    }

    private static List<String> findMissingGranularFgsPermissions(ScanFacts request, List<String> declaredTypes) {
        List<String> missing = new ArrayList<>();
        if (declaredTypes == null) {
            return missing;
        }
        for (String rawType : declaredTypes) {
            if (rawType == null || rawType.isBlank()) {
                continue;
            }
            for (String token : rawType.split("\\|")) {
                String normalized = token.trim().toLowerCase(Locale.ROOT);
                String requiredPerm = FGS_TYPE_TO_PERMISSION.get(normalized);
                if (requiredPerm != null && !hasPermission(request, requiredPerm) && !missing.contains(requiredPerm)) {
                    missing.add(requiredPerm);
                }
            }
        }
        return missing;
    }
}
