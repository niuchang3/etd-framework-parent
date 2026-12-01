package org.etd.compliance.engine.core;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.etd.compliance.engine.controller.dto.ScanRequestDTO;
import org.etd.compliance.engine.controller.vo.ArtifactsBundleVO;
import org.etd.compliance.engine.controller.vo.DetectedSdkVO;
import org.etd.compliance.engine.model.RuleEngineSnapshot;
import org.etd.compliance.engine.model.SdkCatalogModel;
import org.springframework.stereotype.Component;

/** 基于命中 SDK 元数据动态合并去重生成 4 类商店可用交付物。 */
@Component
public class ArtifactGenerator {

    /** 一次性合成 PrivacyInfo.xcprivacy、Data Safety CSV、缺失 SKAN XML 与审核备注模板。 */
    public ArtifactsBundleVO generate(
            ScanRequestDTO request,
            List<DetectedSdkVO> detectedSdks,
            RuleEngineSnapshot snapshot) {
        List<SdkCatalogModel> matchedModels = resolveCatalogModels(detectedSdks, snapshot);
        ArtifactsBundleVO bundle = new ArtifactsBundleVO();
        bundle.setApplePrivacyManifestXml(buildApplePrivacyManifest(matchedModels));
        bundle.setGoogleDataSafetyCsv(buildGoogleDataSafetyCsv(request, matchedModels));
        bundle.setMissingSkAdNetworkXml(buildMissingSkAdNetworkXml(request, matchedModels));
        bundle.setReviewerNotesText(buildReviewerNotes(request, matchedModels));
        return bundle;
    }

    private List<SdkCatalogModel> resolveCatalogModels(
            List<DetectedSdkVO> detectedSdks, RuleEngineSnapshot snapshot) {
        List<SdkCatalogModel> result = new ArrayList<SdkCatalogModel>();
        for (DetectedSdkVO detected : detectedSdks) {
            SdkCatalogModel model = snapshot.getSdkByCode().get(detected.getSdkCode());
            if (model != null) {
                result.add(model);
            }
        }
        return result;
    }

    private String buildApplePrivacyManifest(List<SdkCatalogModel> sdks) {
        Map<String, MergedDataType> dataTypes = new LinkedHashMap<String, MergedDataType>();
        Map<String, Set<String>> apiReasons = new LinkedHashMap<String, Set<String>>();
        boolean hasTracking = false;

        for (SdkCatalogModel sdk : sdks) {
            JsonNode manifest = sdk.getApplePrivacyManifest();
            if (manifest == null || manifest.isMissingNode()) {
                continue;
            }
            if (mergeCollectedDataTypes(manifest.path("collectedDataTypes"), dataTypes)) {
                hasTracking = true;
            }
            mergeRequiredReasonApis(manifest.path("requiredReasonApis"), apiReasons);
        }

        StringBuilder xml = new StringBuilder();
        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        xml.append("<!DOCTYPE plist PUBLIC \"-//Apple//DTD PLIST 1.0//EN\" ")
                .append("\"http://www.apple.com/DTDs/PropertyList-1.0.dtd\">\n");
        xml.append("<plist version=\"1.0\">\n<dict>\n");
        xml.append("  <key>NSPrivacyTracking</key>\n  <").append(hasTracking ? "true" : "false").append("/>\n");
        appendTrackingDomains(xml, sdks);
        appendCollectedDataTypes(xml, dataTypes);
        appendRequiredReasonApis(xml, apiReasons);
        xml.append("</dict>\n</plist>\n");
        return xml.toString();
    }

    private void appendTrackingDomains(StringBuilder xml, List<SdkCatalogModel> sdks) {
        Set<String> domains = new LinkedHashSet<String>();
        for (SdkCatalogModel sdk : sdks) {
            JsonNode manifest = sdk.getApplePrivacyManifest();
            if (manifest == null || manifest.isMissingNode()) {
                continue;
            }
            JsonNode trackingDomains = manifest.path("trackingDomains");
            if (trackingDomains.isArray()) {
                for (JsonNode item : trackingDomains) {
                    String domain = item.asText();
                    if (!domain.isBlank()) {
                        domains.add(domain.trim().toLowerCase(Locale.ROOT));
                    }
                }
            }
        }
        if (domains.isEmpty()) {
            xml.append("  <!-- Only add dedicated tracking-only domains; NEVER add main domains like google.com or facebook.com -->\n");
            xml.append("  <key>NSPrivacyTrackingDomains</key>\n  <array/>\n");
            return;
        }
        xml.append("  <key>NSPrivacyTrackingDomains</key>\n  <array>\n");
        for (String domain : domains) {
            xml.append("    <string>").append(escapeXml(domain)).append("</string>\n");
        }
        xml.append("  </array>\n");
    }

    private boolean mergeCollectedDataTypes(JsonNode nodes, Map<String, MergedDataType> target) {
        boolean hasTracking = false;
        for (JsonNode dt : nodes) {
            String type = dt.path("type").asText();
            if (type.isEmpty()) {
                continue;
            }
            MergedDataType merged = target.get(type);
            if (merged == null) {
                merged = new MergedDataType(type);
                target.put(type, merged);
            }
            boolean linked = dt.path("linked").asBoolean(false);
            boolean tracking = dt.path("tracking").asBoolean(false);
            merged.merge(linked, tracking, dt.path("purposes"));
            if (tracking) {
                hasTracking = true;
            }
        }
        return hasTracking;
    }

    private void mergeRequiredReasonApis(JsonNode apis, Map<String, Set<String>> target) {
        for (JsonNode api : apis) {
            String category = api.path("category").asText();
            if (category.isEmpty()) {
                continue;
            }
            Set<String> reasons = target.get(category);
            if (reasons == null) {
                reasons = new LinkedHashSet<String>();
                target.put(category, reasons);
            }
            for (JsonNode reason : api.path("reasons")) {
                reasons.add(reason.asText());
            }
        }
    }

    private void appendCollectedDataTypes(StringBuilder xml, Map<String, MergedDataType> dataTypes) {
        xml.append("  <key>NSPrivacyCollectedDataTypes</key>\n  <array>\n");
        for (MergedDataType dt : dataTypes.values()) {
            xml.append("    <dict>\n");
            xml.append("      <key>NSPrivacyCollectedDataType</key>\n");
            xml.append("      <string>").append(escapeXml(dt.type)).append("</string>\n");
            xml.append("      <key>NSPrivacyCollectedDataTypeLinked</key>\n");
            xml.append("      <").append(dt.linked ? "true" : "false").append("/>\n");
            xml.append("      <key>NSPrivacyCollectedDataTypeTracking</key>\n");
            xml.append("      <").append(dt.tracking ? "true" : "false").append("/>\n");
            xml.append("      <key>NSPrivacyCollectedDataTypePurposes</key>\n      <array>\n");
            for (String purpose : dt.purposes) {
                xml.append("        <string>").append(escapeXml(purpose)).append("</string>\n");
            }
            xml.append("      </array>\n    </dict>\n");
        }
        xml.append("  </array>\n");
    }

    private void appendRequiredReasonApis(StringBuilder xml, Map<String, Set<String>> apiReasons) {
        xml.append("  <key>NSPrivacyAccessedAPITypes</key>\n  <array>\n");
        for (Map.Entry<String, Set<String>> entry : apiReasons.entrySet()) {
            xml.append("    <dict>\n");
            xml.append("      <key>NSPrivacyAccessedAPIType</key>\n");
            xml.append("      <string>").append(escapeXml(entry.getKey())).append("</string>\n");
            xml.append("      <key>NSPrivacyAccessedAPITypeReasons</key>\n      <array>\n");
            for (String reason : entry.getValue()) {
                xml.append("        <string>").append(escapeXml(reason)).append("</string>\n");
            }
            xml.append("      </array>\n    </dict>\n");
        }
        xml.append("  </array>\n");
    }

    /** 生成对齐 Play Console 5 列规范的 Data Safety 预填参考清单（导入前请以 Play Console 最新导出模板为准）。 */
    private String buildGoogleDataSafetyCsv(ScanRequestDTO request, List<SdkCatalogModel> sdks) {
        Set<String> collected = new LinkedHashSet<String>();
        Set<String> shared = new LinkedHashSet<String>();
        Set<String> purposes = new LinkedHashSet<String>();
        for (SdkCatalogModel sdk : sdks) {
            JsonNode ds = sdk.getGoogleDataSafety();
            if (ds == null || ds.isMissingNode()) {
                continue;
            }
            addArrayTexts(ds.path("collected"), collected);
            addArrayTexts(ds.path("shared"), shared);
            addArrayTexts(ds.path("purposes"), purposes);
        }

        StringBuilder csv = new StringBuilder();
        csv.append("Question ID,Response ID,Answer requirement,Question label,Response value\n");
        csv.append("PSL_DATA_COLLECTION_COLLECTS_PERSONAL_DATA,,REQUIRED,Does your app collect or share any of the required user data types?,")
                .append(collected.isEmpty() ? "FALSE" : "TRUE").append("\n");
        boolean encryptedInTransit = !Boolean.TRUE.equals(request.getUsesCleartextTraffic())
                && !Boolean.TRUE.equals(request.getAtsAllowsArbitraryLoads());
        csv.append("PSL_DATA_COLLECTION_ENCRYPTED_IN_TRANSIT,,REQUIRED,Is all of the user data collected by your app encrypted in transit?,")
                .append(encryptedInTransit ? "TRUE" : "FALSE").append("\n");
        boolean hasAccountDeletion = Boolean.TRUE.equals(request.getHasAccountDeletionFlow());
        csv.append("PSL_DATA_COLLECTION_USER_REQUEST_DELETE,,OPTIONAL,Do you provide a way for users to request that their data is deleted?,")
                .append(hasAccountDeletion ? "TRUE" : "FALSE").append("\n");
        for (String dataType : collected) {
            csv.append("PSL_DATA_TYPE_COLLECTED,").append(dataType)
                    .append(",MULTIPLE_CHOICE,Collected data type: ").append(dataType).append(",TRUE\n");
        }
        for (String dataType : shared) {
            csv.append("PSL_DATA_TYPE_SHARED,").append(dataType)
                    .append(",MULTIPLE_CHOICE,Shared data type: ").append(dataType).append(",TRUE\n");
        }
        for (String purpose : purposes) {
            csv.append("PSL_DATA_USAGE_PURPOSE,").append(purpose)
                    .append(",MULTIPLE_CHOICE,Data usage purpose: ").append(purpose).append(",TRUE\n");
        }
        return csv.toString();
    }

    private void addArrayTexts(JsonNode arrayNode, Set<String> target) {
        if (arrayNode != null && arrayNode.isArray()) {
            for (JsonNode item : arrayNode) {
                String text = item.asText();
                if (!text.isEmpty()) {
                    target.add(text);
                }
            }
        }
    }

    private String buildMissingSkAdNetworkXml(ScanRequestDTO request, List<SdkCatalogModel> sdks) {
        Set<String> existing = new LinkedHashSet<String>();
        if (request.getSkadnetworkIds() != null) {
            for (String id : request.getSkadnetworkIds()) {
                if (id != null && !id.isBlank()) {
                    existing.add(id.trim().toLowerCase(Locale.ROOT));
                }
            }
        }
        Set<String> missing = new LinkedHashSet<String>();
        for (SdkCatalogModel sdk : sdks) {
            if (sdk.getSkadnetworkIds() == null) {
                continue;
            }
            for (String requiredId : sdk.getSkadnetworkIds()) {
                if (!existing.contains(requiredId.toLowerCase(Locale.ROOT))) {
                    missing.add(requiredId);
                }
            }
        }
        if (missing.isEmpty()) {
            return "<!-- All recommended SKAdNetworkIdentifiers for detected SDKs are present. -->";
        }
        StringBuilder xml = new StringBuilder();
        xml.append("<key>SKAdNetworkItems</key>\n<array>\n");
        for (String id : missing) {
            xml.append("  <dict>\n    <key>SKAdNetworkIdentifier</key>\n    <string>")
                    .append(escapeXml(id)).append("</string>\n  </dict>\n");
        }
        xml.append("</array>\n");
        return xml.toString();
    }

    private String escapeXml(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }

    private String buildReviewerNotes(ScanRequestDTO request, List<SdkCatalogModel> sdks) {
        StringBuilder notes = new StringBuilder();
        notes.append("=== Notes for App Review (Pre-flight Template) ===\n");
        notes.append("App Identifier: ").append(request.getAppIdentifier()).append("\n");
        notes.append("Demo Account: [Provide active test email & password here]\n");
        notes.append("Walkthrough Video (Recommended for Guideline 2.1): [Paste physical device video URL]\n");
        if (Boolean.TRUE.equals(request.getSupportsAccountCreation())) {
            notes.append("Account Deletion Path: Settings > Account > Delete Account (immediate self-service).\n");
        }
        notes.append("Integrated Third-Party SDKs:\n");
        if (sdks.isEmpty()) {
            notes.append("- None detected\n");
        } else {
            for (SdkCatalogModel sdk : sdks) {
                notes.append("- ").append(sdk.getSdkName())
                        .append(" (").append(sdk.getSdkCategory()).append(")\n");
            }
        }
        return notes.toString();
    }

    private static final class MergedDataType {
        private final String type;
        private boolean linked;
        private boolean tracking;
        private final Set<String> purposes = new LinkedHashSet<String>();

        private MergedDataType(String type) {
            this.type = type;
        }

        private void merge(boolean linkedFlag, boolean trackingFlag, JsonNode purposeNodes) {
            if (linkedFlag) {
                this.linked = true;
            }
            if (trackingFlag) {
                this.tracking = true;
            }
            if (purposeNodes != null && purposeNodes.isArray()) {
                for (JsonNode purpose : purposeNodes) {
                    String text = purpose.asText();
                    if (!text.isEmpty()) {
                        this.purposes.add(text);
                    }
                }
            }
        }
    }
}
