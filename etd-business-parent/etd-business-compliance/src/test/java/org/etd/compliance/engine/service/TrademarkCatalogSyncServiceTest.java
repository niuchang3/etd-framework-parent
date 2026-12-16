package org.etd.compliance.engine.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import org.etd.compliance.engine.config.ComplianceProbeProperties;
import org.etd.compliance.engine.constant.ComplianceEngineConstant;
import org.etd.compliance.engine.entity.ComplianceTrademarkCatalogEntity;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/** 开源 Simple Icons 商标词库解析与停用词过滤单元测试。 */
class TrademarkCatalogSyncServiceTest {

    @Test
    void shouldParseSimpleIconsJsonAndFilterGenericStopwords() {
        ObjectMapper objectMapper = new ObjectMapper();
        ComplianceProbeProperties probeProperties = new ComplianceProbeProperties();
        TrademarkCatalogSyncService syncService = new TrademarkCatalogSyncService(
                null, null, null, probeProperties, objectMapper);

        String sampleJson = """
                [
                  {
                    "title": "Samsung",
                    "slug": "samsung",
                    "source": "https://www.samsung.com/",
                    "guidelines": "https://www.samsung.com/us/common/legal.html",
                    "aliases": { "aka": ["Samsung Electronics"] }
                  },
                  {
                    "title": "Flow",
                    "slug": "flow",
                    "source": "https://flow.org/"
                  },
                  {
                    "title": "X",
                    "slug": "x",
                    "source": "https://x.com/"
                  }
                ]
                """;

        Instant now = Instant.now();
        List<ComplianceTrademarkCatalogEntity> parsed = syncService.parseSimpleIconsJson(sampleJson, now);
        Assertions.assertEquals(1, parsed.size());

        ComplianceTrademarkCatalogEntity samsung = parsed.get(0);
        Assertions.assertEquals("samsung", samsung.getBrandCode());
        Assertions.assertEquals("Samsung", samsung.getBrandName());
        Assertions.assertEquals(ComplianceEngineConstant.SOURCE_CODE_SIMPLE_ICONS, samsung.getSourceCode());
        Assertions.assertEquals(ComplianceEngineConstant.TRADEMARK_SCOPE_TITLE_ONLY, samsung.getMatchScope());
        Assertions.assertEquals("https://www.samsung.com/us/common/legal.html", samsung.getSourceUrl());
        Assertions.assertTrue(samsung.getAliasesJson().contains("Samsung Electronics"));
    }
}
