package org.etd.compliance.engine.core;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.IntNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import java.time.Instant;
import org.etd.compliance.engine.constant.CollectionIssue;
import org.etd.compliance.engine.constant.CollectionStatus;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.constant.EvidenceCode;
import org.etd.compliance.engine.constant.EvidenceConfidence;
import org.etd.compliance.engine.constant.EvidenceScope;
import org.etd.compliance.engine.constant.EvidenceSource;
import org.etd.compliance.engine.controller.vo.AppAdsTxtProbeVO;
import org.etd.compliance.engine.controller.vo.StoreApiProbeVO;
import org.etd.compliance.engine.model.EvidenceIndex;
import org.etd.compliance.engine.model.ScanEvidence;

/** 将在线探测转换为可追溯的观测，禁止把公开商店版本当成本次上传构建。 */
public final class OnlineEvidence {

    private static final String COLLECTOR = "server-2.0";
    private static final String CRASH_RATE = "userPerceivedCrashRate";
    private static final String ANR_RATE = "userPerceivedAnrRate";
    private static final String STORE_BUILD = "store";

    private final EvidenceIndex index;
    private final String build;
    private final String version;
    private final Instant now = Instant.now();

    public OnlineEvidence(EvidenceIndex index, String build, String version) {
        this.index = index;
        this.build = build;
        this.version = version;
    }

    /** 网页可达性与正文完整性各自判断，不保存响应正文、查询串和异常原文。 */
    public void addProbes(AppAdsTxtProbeVO probe, StoreApiProbeVO store) {
        if (probe != null) {
            addWeb(EvidenceCode.PRIVACY_PAGE, probe.getPrivacyPolicyUrl(), probe.getPrivacyPolicyHttpStatus(),
                    probe.getPrivacyPolicyError());
            addWeb(EvidenceCode.SUPPORT_PAGE, probe.getSupportUrl(), probe.getSupportUrlHttpStatus(), probe.getSupportUrlError());
            addWeb(EvidenceCode.LANDING_PAGE, probe.getAdLandingPageUrl(), probe.getAdLandingPageHttpStatus(),
                    probe.getAdLandingPageError());
            addWeb(EvidenceCode.ADS_FILE, probe.getDomain(), probe.getAppAdsTxtHttpStatus(), probe.getErrorMessage());
            addWeb(EvidenceCode.DEEP_LINK_FILE, probe.getDeepLinkWellKnownUrl(), probe.getDeepLinkHttpStatus(),
                    probe.getDeepLinkError());
        }
        if (store != null) {
            addStore(store);
        }
    }

    private void addWeb(EvidenceCode code, String target, int status, String error) {
        if (target == null && error == null) {
            return;
        }
        boolean failed = status >= 500 || status == 408 || status == 429 || status <= 0;
        CollectionStatus state = failed ? CollectionStatus.COLLECTION_FAILED : CollectionStatus.COMPLETE;
        JsonNode value = failed ? null : IntNode.valueOf(status);
        addCurrent(code, EvidenceSource.WEB_PROBE, state, value);
    }

    private void addStore(StoreApiProbeVO store) {
        boolean publicStore = ComplianceEngineConstant.STORE_API_APPLE_PUBLIC.equals(store.getProvider());
        EvidenceSource source = publicStore ? EvidenceSource.PUBLIC_STORE : EvidenceSource.STORE_API;
        CollectionStatus state = store.isConnected() ? CollectionStatus.COMPLETE : CollectionStatus.COLLECTION_FAILED;
        addPublished(EvidenceCode.STORE_METADATA, store.getStoreVersion(), store, source, state);
        addPublished(EvidenceCode.STORE_TITLE, store.getStoreAppName(), store, source, state);
        addPublished(EvidenceCode.STORE_DESCRIPTION_TEXT, store.getStoreDescription(), store, source, state);
        addPublished(EvidenceCode.SUPPORT_URL, store.getStoreSupportUrl(), store, source, state);
        if (publicStore) {
            return;
        }
        boolean apple = ComplianceEngineConstant.STORE_API_APPLE_ASC.equals(store.getProvider());
        EvidenceCode field = apple ? EvidenceCode.STORE_PRODUCTS : EvidenceCode.STORE_VITALS;
        JsonNode value = apple ? IntNode.valueOf(store.getIapProductStates().size()) : vitals(store);
        state = storeStatus(store, apple);
        if (state == CollectionStatus.COLLECTION_FAILED || state == CollectionStatus.NOT_COLLECTED) {
            value = null;
        }
        ScanEvidence observation = new ScanEvidence(field, source, EvidenceScope.STORE_BACKEND, issue(state),
                state, value, store.getProvider(), now,
                COLLECTOR, STORE_BUILD, store.getStoreVersion(), EvidenceConfidence.LIMITED, false);
        index.getObservations().add(observation);
        index.resolve(field, state);
    }

    private CollectionStatus storeStatus(StoreApiProbeVO store, boolean apple) {
        boolean observed = apple ? !store.getIapProductStates().isEmpty()
                : store.getVitalsWindowEnd() != null
                && (store.getUserPerceivedCrashRate() != null || store.getUserPerceivedAnrRate() != null);
        if ((!store.isConnected() || !observed) && store.getErrorMessage() != null) {
            return CollectionStatus.COLLECTION_FAILED;
        }
        if (!store.isConnected() || !apple && !observed) {
            return CollectionStatus.NOT_COLLECTED;
        }
        boolean complete = apple ? store.isIapQueryComplete() : observed
                && store.getUserPerceivedCrashRate() != null && store.getUserPerceivedAnrRate() != null;
        return complete && store.getErrorMessage() == null ? CollectionStatus.COMPLETE : CollectionStatus.PARTIAL;
    }

    private JsonNode vitals(StoreApiProbeVO store) {
        ObjectNode rates = JsonNodeFactory.instance.objectNode();
        if (store.getUserPerceivedCrashRate() != null) {
            rates.put(CRASH_RATE, store.getUserPerceivedCrashRate());
        }
        if (store.getUserPerceivedAnrRate() != null) {
            rates.put(ANR_RATE, store.getUserPerceivedAnrRate());
        }
        if (store.getVitalsWindowEnd() != null && !rates.isEmpty()) {
            rates.put("vitalsWindowEnd", store.getVitalsWindowEnd().toString());
        }
        return rates.isEmpty() ? null : rates;
    }

    private void addPublished(EvidenceCode code, String text, StoreApiProbeVO store, EvidenceSource source,
            CollectionStatus state) {
        if (text == null && code != EvidenceCode.STORE_METADATA) {
            return;
        }
        if (state == CollectionStatus.COMPLETE && (text == null || text.isBlank())) {
            state = CollectionStatus.NOT_COLLECTED;
        }
        TextNode value = state == CollectionStatus.COMPLETE ? TextNode.valueOf(text) : null;
        EvidenceScope scope = source == EvidenceSource.PUBLIC_STORE ? EvidenceScope.PUBLIC_LISTING : EvidenceScope.STORE_BACKEND;
        ScanEvidence observation = new ScanEvidence(code, source, scope, issue(state), state, value, store.getProvider(), now,
                COLLECTOR, STORE_BUILD, store.getStoreVersion(), EvidenceConfidence.LIMITED, false);
        index.getObservations().add(observation);
    }

    /** 在线探测只传递固定原因，异常原文可能含网址、授权信息或请求参数。 */
    private CollectionIssue issue(CollectionStatus state) {
        return switch (state) {
            case COMPLETE -> null;
            case PARTIAL -> CollectionIssue.INCOMPLETE_RESPONSE;
            case NOT_COLLECTED -> CollectionIssue.NO_RESULT;
            case COLLECTION_FAILED -> CollectionIssue.PROBE_FAILED;
            case CONFLICT -> throw new IllegalArgumentException("探测器不能自行判定证据冲突");
        };
    }

    private void addCurrent(EvidenceCode code, EvidenceSource source, CollectionStatus state, JsonNode value) {
        EvidenceConfidence confidence = state == CollectionStatus.COMPLETE
                ? EvidenceConfidence.OBSERVED : EvidenceConfidence.LIMITED;
        ScanEvidence observation = new ScanEvidence(code, source, EvidenceScope.WEB_RESOURCE, issue(state),
                state, value, code.getCode(), now,
                COLLECTOR, build, version, confidence, true);
        index.getObservations().add(observation);
        index.resolve(code, state);
    }
}
