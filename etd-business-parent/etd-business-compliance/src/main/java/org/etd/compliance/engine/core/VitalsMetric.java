package org.etd.compliance.engine.core;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;

/** 查询同一报告日的官方 28 天用户加权值。禁止对每日比率自行求平均。 */
@RequiredArgsConstructor
enum VitalsMetric {
    CRASH("/crashRateMetricSet:query", "userPerceivedCrashRate28dUserWeighted"),
    ANR("/anrRateMetricSet:query", "userPerceivedAnrRate28dUserWeighted");

    static final int REPORT_LAG_DAYS = 3;
    final String path;
    final String name;

    String payload(ObjectMapper mapper, LocalDate day) throws Exception {
        Map<String, Integer> start = date(day);
        Map<String, Integer> end = date(day.plusDays(1));
        Map<String, Object> timeline = Map.of("aggregationPeriod", "DAILY", "startTime", start, "endTime", end);
        List<String> metrics = List.of(name);
        Map<String, Object> query = Map.of("timelineSpec", timeline, "metrics", metrics);
        return mapper.writeValueAsString(query);
    }

    private Map<String, Integer> date(LocalDate day) {
        return Map.of("year", day.getYear(), "month", day.getMonthValue(), "day", day.getDayOfMonth());
    }

    Double rate(JsonNode response, LocalDate day) {
        JsonNode rows = response.path("rows");
        if (!rows.isArray() || rows.size() != 1 || !response.path("nextPageToken").asText("").isBlank()) {
            return null;
        }
        JsonNode row = rows.get(0);
        JsonNode start = row.path("startTime");
        if (start.path("year").asInt() != day.getYear() || start.path("month").asInt() != day.getMonthValue()
                || start.path("day").asInt() != day.getDayOfMonth() || !row.path("dimensions").isEmpty()
                || !"DAILY".equals(row.path("aggregationPeriod").asText("DAILY"))) {
            return null;
        }
        JsonNode metrics = row.path("metrics");
        if (!metrics.isArray() || metrics.size() != 1 || !name.equals(metrics.get(0).path("metric").asText())) {
            return null;
        }
        JsonNode value = metrics.get(0).path("decimalValue").path("value");
        if (!value.isTextual() && !value.isNumber()) {
            return null;
        }
        double rate = value.asDouble(Double.NaN);
        return rate >= 0 && rate <= 1 ? rate : null;
    }
}
