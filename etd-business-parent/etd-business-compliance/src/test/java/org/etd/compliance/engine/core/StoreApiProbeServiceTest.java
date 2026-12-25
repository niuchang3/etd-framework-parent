package org.etd.compliance.engine.core;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import org.etd.compliance.engine.config.ComplianceProbeProperties;
import org.etd.compliance.engine.controller.dto.AppleStoreConnectCredentialDTO;
import org.etd.compliance.engine.controller.vo.StoreApiProbeVO;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/** 商店 API 只读采集服务单元测试：校验 Apple ES256 JWT、Google RS256 断言及响应解析。 */
class StoreApiProbeServiceTest {

    private final StoreApiProbeService service =
            new StoreApiProbeService(new ComplianceProbeProperties(), new ObjectMapper());

    @Test
    void shouldSignValidAppleEs256JwtWith64ByteP1363Signature() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("EC");
        kpg.initialize(new ECGenParameterSpec("secp256r1"));
        KeyPair pair = kpg.generateKeyPair();
        String pem = "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----";

        AppleStoreConnectCredentialDTO cred = new AppleStoreConnectCredentialDTO();
        cred.setIssuerId("11111111-2222-3333-4444-555555555555");
        cred.setKeyId("ABC123DEF4");
        cred.setPrivateKeyPem(pem);

        String jwt = service.signAppleEs256Jwt(cred);
        String[] parts = jwt.split("\\.");
        Assertions.assertEquals(3, parts.length);
        byte[] sigBytes = Base64.getUrlDecoder().decode(parts[2]);
        Assertions.assertEquals(64, sigBytes.length);
    }

    @Test
    void shouldSignValidGoogleRs256Assertion() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        KeyPair pair = kpg.generateKeyPair();
        String pem = "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----";

        String jwt = service.signGoogleRs256Assertion("readonly@demo.iam.gserviceaccount.com", pem);
        String[] parts = jwt.split("\\.");
        Assertions.assertEquals(3, parts.length);
        Assertions.assertTrue(parts[2].length() > 100);
    }

    @Test
    void shouldParseItunesLookupAppleIapAndGoogleVitalsResponses() throws Exception {
        StoreApiProbeVO vo = new StoreApiProbeVO();
        String itunesJson = "{\"resultCount\":1,\"results\":[{\"trackName\":\"Focus Pro\","
                + "\"version\":\"2.3.1\",\"description\":\"Minimal focus timer\","
                + "\"sellerUrl\":\"https://focus.example.com/support\","
                + "\"currentVersionReleaseDate\":\"2026-10-01T00:00:00Z\","
                + "\"contentAdvisoryRating\":\"4+\"}]}";
        service.applyItunesLookupResponse(itunesJson, vo);
        Assertions.assertTrue(vo.isConnected());
        Assertions.assertEquals("Focus Pro", vo.getStoreAppName());
        Assertions.assertEquals("https://focus.example.com/support", vo.getStoreSupportUrl());

        String ascIapJson = "{\"data\":["
                + "{\"id\":\"1\",\"attributes\":{\"productId\":\"com.app.lifetime\",\"state\":\"MISSING_METADATA\"}},"
                + "{\"id\":\"2\",\"attributes\":{\"productId\":\"com.app.yearly\",\"state\":\"APPROVED\"}}]}";
        Assertions.assertTrue(service.collectAppleProducts(ascIapJson, false, vo));
        Assertions.assertEquals("MISSING_METADATA", vo.getIapProductStates().get("com.app.lifetime"));
        String incomplete = """
                {"data":[{"relationships":{"subscriptions":{"data":[{"id":"1"}]}}}],"included":[]}
                """;
        Assertions.assertFalse(service.collectAppleProducts(incomplete, true, vo));
        String next = "{\"links\":{\"next\":\"page2\"},\"data\":[]}";
        Assertions.assertFalse(service.collectAppleProducts(next, false, vo));
    }

    @Test
    void shouldOnlyUseOverallWeightedMetricForRequestedDay() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        LocalDate day = LocalDate.of(2026, 11, 30);
        String body = """
                {"rows":[{"startTime":{"year":2026,"month":11,"day":30},
                  "metrics":[{"metric":"userPerceivedCrashRate28dUserWeighted","decimalValue":{"value":"0.0215"}}]}]}
                """;
        Assertions.assertEquals(0.0215D, VitalsMetric.CRASH.rate(mapper.readTree(body), day));
        Assertions.assertNull(VitalsMetric.CRASH.rate(mapper.readTree(body), day.plusDays(1)));
        Assertions.assertNull(VitalsMetric.ANR.rate(mapper.readTree(body), day));
        for (String altered : List.of(body.replace("28dUserWeighted", ""), body.replace("0.0215", "1.2"),
                body.replace("0.0215", "NaN"), body.replace("0.0215", "-0.2"),
                body.replace("\"metrics\"", "\"dimensions\":[{}],\"metrics\""))) {
            Assertions.assertNull(VitalsMetric.CRASH.rate(mapper.readTree(altered), day));
        }
        String query = VitalsMetric.ANR.payload(mapper, day);
        Assertions.assertEquals("userPerceivedAnrRate28dUserWeighted", mapper.readTree(query).at("/metrics/0").asText());
        Assertions.assertEquals(12, mapper.readTree(query).at("/timelineSpec/endTime/month").asInt());
    }
}
