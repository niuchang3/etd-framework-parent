package org.etd.framework.event.core.codec;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.TimeZone;

/**
 * 事件消息发生时间反序列化器。
 * <p>
 * 支持统一事件协议中的年月日时分秒、带时区或不带时区的 ISO-8601 格式以及毫秒/秒时间戳。
 */
public class EventInstantDeserializer extends JsonDeserializer<Instant> {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE;

    private static final ZoneId DEFAULT_ZONE_ID = ZoneId.of("Asia/Shanghai");

    @Override
    public Instant deserialize(JsonParser parser, DeserializationContext context) throws IOException {
        if (JsonToken.VALUE_NUMBER_INT.equals(parser.currentToken())) {
            long epochMilli = parser.getLongValue();
            return Instant.ofEpochMilli(epochMilli);
        }
        if (JsonToken.VALUE_NUMBER_FLOAT.equals(parser.currentToken())) {
            BigDecimal decimal = parser.getDecimalValue();
            return parseFromBigDecimal(decimal);
        }
        String value = parser.getValueAsString();
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        ZoneId zoneId = resolveZoneId(context);
        return parseInstant(trimmed, zoneId);
    }

    private ZoneId resolveZoneId(DeserializationContext context) {
        if (context == null) {
            return DEFAULT_ZONE_ID;
        }
        TimeZone timeZone = context.getTimeZone();
        if (timeZone == null) {
            return DEFAULT_ZONE_ID;
        }
        return timeZone.toZoneId();
    }

    private Instant parseInstant(String text, ZoneId zoneId) {
        if (isDecimalNumeric(text)) {
            if (text.contains(".")) {
                BigDecimal decimal = new BigDecimal(text);
                return parseFromBigDecimal(decimal);
            }
            long epochMilli = Long.parseLong(text);
            return Instant.ofEpochMilli(epochMilli);
        }
        String normalized = normalizeDateTimeString(text);
        try {
            OffsetDateTime offsetDateTime = OffsetDateTime.parse(normalized);
            return offsetDateTime.toInstant();
        } catch (DateTimeParseException offsetException) {
            try {
                LocalDateTime localDateTime = LocalDateTime.parse(normalized);
                return localDateTime.atZone(zoneId).toInstant();
            } catch (DateTimeParseException localDateTimeException) {
                LocalDate localDate = LocalDate.parse(normalized, DATE_FORMATTER);
                return localDate.atStartOfDay(zoneId).toInstant();
            }
        }
    }

    private Instant parseFromBigDecimal(BigDecimal decimal) {
        long seconds = decimal.longValue();
        BigDecimal fraction = decimal.remainder(BigDecimal.ONE);
        int nanos = fraction.movePointRight(9).intValue();
        return Instant.ofEpochSecond(seconds, nanos);
    }

    private String normalizeDateTimeString(String text) {
        if (text.length() > 10 && text.charAt(10) == ' ') {
            String datePart = text.substring(0, 10);
            String timePart = text.substring(11);
            return datePart + 'T' + timePart;
        }
        return text;
    }

    private boolean isDecimalNumeric(String text) {
        if (text.isEmpty()) {
            return false;
        }
        int startIndex = 0;
        if (text.charAt(0) == '-') {
            if (text.length() == 1) {
                return false;
            }
            startIndex = 1;
        }
        boolean dotSeen = false;
        for (int i = startIndex; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '.') {
                if (dotSeen) {
                    return false;
                }
                dotSeen = true;
            } else if (!Character.isDigit(c)) {
                return false;
            }
        }
        return true;
    }
}
