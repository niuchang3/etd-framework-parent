package org.etd.framework.starter.web;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalTimeDeserializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateSerializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalTimeSerializer;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Date;
import java.util.function.Function;

/**
 * Web 接口时间序列化规范。
 * <p>
 * 时间点统一转换到配置时区，以年月日时分秒输出，不包含毫秒和时区后缀。
 * 反序列化兼容 yyyy-MM-dd HH:mm:ss、ISO 格式以及毫秒/秒时间戳。
 * 无时区的本地日期时间按配置时区解释。
 */
final class WebJacksonTimeModule {

    /** HTTP 时间点显示格式，精确到秒。 */
    private static final String DATE_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";

    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern(DATE_TIME_PATTERN);

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE;

    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm:ss");

    private WebJacksonTimeModule() {
    }

    static JavaTimeModule create(ZoneId zoneId) {
        JavaTimeModule module = new JavaTimeModule();
        module.addSerializer(Instant.class, instantSerializer(zoneId, Function.identity()));
        module.addDeserializer(Instant.class, instantDeserializer(zoneId));
        // 仅适配第三方边界的传统日期返回值，业务模型仍使用 Instant。
        module.addSerializer(Date.class, instantSerializer(zoneId, Date::toInstant));
        module.addDeserializer(Date.class, dateDeserializer(zoneId));
        module.addSerializer(OffsetDateTime.class, instantSerializer(zoneId, OffsetDateTime::toInstant));
        module.addDeserializer(OffsetDateTime.class, offsetDateTimeDeserializer(zoneId));
        module.addSerializer(ZonedDateTime.class, instantSerializer(zoneId, ZonedDateTime::toInstant));
        module.addDeserializer(ZonedDateTime.class, zonedDateTimeDeserializer(zoneId));
        module.addSerializer(LocalDateTime.class, localDateTimeSerializer(zoneId));
        module.addDeserializer(LocalDateTime.class, localDateTimeDeserializer(zoneId));
        module.addSerializer(LocalDate.class, new LocalDateSerializer(DATE_FORMATTER));
        module.addDeserializer(LocalDate.class, localDateDeserializer(zoneId));
        module.addSerializer(LocalTime.class, new LocalTimeSerializer(TIME_FORMATTER));
        module.addDeserializer(LocalTime.class, new LocalTimeDeserializer(TIME_FORMATTER));
        return module;
    }

    private static <T> JsonSerializer<T> instantSerializer(ZoneId zoneId, Function<T, Instant> converter) {
        return new JsonSerializer<>() {
            @Override
            public void serialize(T value, JsonGenerator generator, SerializerProvider serializers)
                    throws IOException {
                Instant instant = converter.apply(value);
                ZonedDateTime zonedDateTime = instant.atZone(zoneId);
                String formatted = DATE_TIME_FORMATTER.format(zonedDateTime);
                generator.writeString(formatted);
            }
        };
    }

    private static JsonSerializer<LocalDateTime> localDateTimeSerializer(ZoneId zoneId) {
        return new JsonSerializer<>() {
            @Override
            public void serialize(LocalDateTime value, JsonGenerator generator, SerializerProvider serializers)
                    throws IOException {
                ZonedDateTime zonedDateTime = value.atZone(zoneId);
                String formatted = DATE_TIME_FORMATTER.format(zonedDateTime);
                generator.writeString(formatted);
            }
        };
    }

    private static JsonDeserializer<Instant> instantDeserializer(ZoneId zoneId) {
        return new JsonDeserializer<>() {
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
                return parseInstant(trimmed, zoneId);
            }
        };
    }

    private static JsonDeserializer<Date> dateDeserializer(ZoneId zoneId) {
        return new JsonDeserializer<>() {
            @Override
            public Date deserialize(JsonParser parser, DeserializationContext context) throws IOException {
                if (JsonToken.VALUE_NUMBER_INT.equals(parser.currentToken())) {
                    long epochMilli = parser.getLongValue();
                    return new Date(epochMilli);
                }
                if (JsonToken.VALUE_NUMBER_FLOAT.equals(parser.currentToken())) {
                    BigDecimal decimal = parser.getDecimalValue();
                    Instant instant = parseFromBigDecimal(decimal);
                    return Date.from(instant);
                }
                String value = parser.getValueAsString();
                if (value == null || value.isBlank()) {
                    return null;
                }
                String trimmed = value.trim();
                Instant instant = parseInstant(trimmed, zoneId);
                return Date.from(instant);
            }
        };
    }

    private static JsonDeserializer<OffsetDateTime> offsetDateTimeDeserializer(ZoneId zoneId) {
        return new JsonDeserializer<>() {
            @Override
            public OffsetDateTime deserialize(JsonParser parser, DeserializationContext context) throws IOException {
                if (JsonToken.VALUE_NUMBER_INT.equals(parser.currentToken())) {
                    long epochMilli = parser.getLongValue();
                    Instant instant = Instant.ofEpochMilli(epochMilli);
                    return instant.atZone(zoneId).toOffsetDateTime();
                }
                if (JsonToken.VALUE_NUMBER_FLOAT.equals(parser.currentToken())) {
                    BigDecimal decimal = parser.getDecimalValue();
                    Instant instant = parseFromBigDecimal(decimal);
                    return instant.atZone(zoneId).toOffsetDateTime();
                }
                String value = parser.getValueAsString();
                if (value == null || value.isBlank()) {
                    return null;
                }
                String trimmed = value.trim();
                Instant instant = parseInstant(trimmed, zoneId);
                return instant.atZone(zoneId).toOffsetDateTime();
            }
        };
    }

    private static JsonDeserializer<ZonedDateTime> zonedDateTimeDeserializer(ZoneId zoneId) {
        return new JsonDeserializer<>() {
            @Override
            public ZonedDateTime deserialize(JsonParser parser, DeserializationContext context) throws IOException {
                if (JsonToken.VALUE_NUMBER_INT.equals(parser.currentToken())) {
                    long epochMilli = parser.getLongValue();
                    Instant instant = Instant.ofEpochMilli(epochMilli);
                    return instant.atZone(zoneId);
                }
                if (JsonToken.VALUE_NUMBER_FLOAT.equals(parser.currentToken())) {
                    BigDecimal decimal = parser.getDecimalValue();
                    Instant instant = parseFromBigDecimal(decimal);
                    return instant.atZone(zoneId);
                }
                String value = parser.getValueAsString();
                if (value == null || value.isBlank()) {
                    return null;
                }
                String trimmed = value.trim();
                Instant instant = parseInstant(trimmed, zoneId);
                return instant.atZone(zoneId);
            }
        };
    }

    private static JsonDeserializer<LocalDateTime> localDateTimeDeserializer(ZoneId zoneId) {
        return new JsonDeserializer<>() {
            @Override
            public LocalDateTime deserialize(JsonParser parser, DeserializationContext context) throws IOException {
                String value = parser.getValueAsString();
                if (value == null || value.isBlank()) {
                    return null;
                }
                String trimmed = value.trim();
                String normalized = normalizeDateTimeString(trimmed);
                try {
                    OffsetDateTime offsetDateTime = OffsetDateTime.parse(normalized);
                    return offsetDateTime.atZoneSameInstant(zoneId).toLocalDateTime();
                } catch (DateTimeParseException ignored) {
                    return LocalDateTime.parse(normalized);
                }
            }
        };
    }

    private static JsonDeserializer<LocalDate> localDateDeserializer(ZoneId zoneId) {
        return new JsonDeserializer<>() {
            @Override
            public LocalDate deserialize(JsonParser parser, DeserializationContext context) throws IOException {
                if (JsonToken.VALUE_NUMBER_INT.equals(parser.currentToken())) {
                    long epochMilli = parser.getLongValue();
                    Instant instant = Instant.ofEpochMilli(epochMilli);
                    return instant.atZone(zoneId).toLocalDate();
                }
                String value = parser.getValueAsString();
                if (value == null || value.isBlank()) {
                    return null;
                }
                String trimmed = value.trim();
                return LocalDate.parse(trimmed, DATE_FORMATTER);
            }
        };
    }

    private static Instant parseInstant(String text, ZoneId zoneId) {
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

    private static Instant parseFromBigDecimal(BigDecimal decimal) {
        long seconds = decimal.longValue();
        BigDecimal fraction = decimal.remainder(BigDecimal.ONE);
        int nanos = fraction.movePointRight(9).intValue();
        return Instant.ofEpochSecond(seconds, nanos);
    }

    private static String normalizeDateTimeString(String text) {
        if (text.length() > 10 && text.charAt(10) == ' ') {
            String datePart = text.substring(0, 10);
            String timePart = text.substring(11);
            return datePart + 'T' + timePart;
        }
        return text;
    }

    private static boolean isDecimalNumeric(String text) {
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
