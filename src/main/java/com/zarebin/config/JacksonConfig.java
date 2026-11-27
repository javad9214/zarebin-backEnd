package com.zarebin.config;

import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.deser.DeserializationProblemHandler;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.time.DateTimeException;
import java.time.LocalDateTime;

/**
 * Tolerates date-time strings written with Persian (۰-۹, U+06F0-U+06F9) or
 * Arabic-Indic (٠-٩, U+0660-U+0669) digits in request bodies. Phones set to a
 * Persian system locale make java.time/text formatting emit localized digits
 * (e.g. "۲۰۲۶-۱۱-۲۶T۱۸:۳۹"), and app versions already shipped to users send
 * them, so the API normalizes them instead of rejecting the whole submit.
 */
@Configuration
public class JacksonConfig {

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer persianDigitJacksonCustomizer() {
        return builder -> builder.postConfigurer(objectMapper ->
                objectMapper.addHandler(new PersianDigitLocalDateTimeHandler()));
    }

    /**
     * Runs only after the regular parse has already failed, so valid input
     * keeps exactly its current behavior.
     */
    static final class PersianDigitLocalDateTimeHandler extends DeserializationProblemHandler {

        @Override
        public Object handleWeirdStringValue(DeserializationContext ctxt, Class<?> targetType,
                                             String valueToConvert, String failureMsg) throws IOException {
            if (targetType != LocalDateTime.class) {
                return NOT_HANDLED;
            }
            String normalized = normalizeDigits(valueToConvert);
            if (normalized == valueToConvert) { // reference equality: no localized digits found
                return NOT_HANDLED;
            }
            try {
                // ISO_LOCAL_DATE_TIME accepts "yyyy-MM-dd'T'HH:mm" with optional
                // seconds/fraction, covering all the DTO @JsonFormat patterns in use.
                return LocalDateTime.parse(normalized);
            } catch (DateTimeException e) {
                return NOT_HANDLED;
            }
        }

        /** Returns the input reference unchanged when nothing needed replacing. */
        private static String normalizeDigits(String value) {
            StringBuilder sb = null;
            for (int i = 0; i < value.length(); i++) {
                char c = value.charAt(i);
                if (c >= '\u06F0' && c <= '\u06F9') { // Extended Arabic-Indic (Persian)
                    if (sb == null) {
                        sb = new StringBuilder(value);
                    }
                    sb.setCharAt(i, (char) (c - '\u06F0' + '0'));
                } else if (c >= '\u0660' && c <= '\u0669') { // Arabic-Indic
                    if (sb == null) {
                        sb = new StringBuilder(value);
                    }
                    sb.setCharAt(i, (char) (c - '\u0660' + '0'));
                }
            }
            return sb == null ? value : sb.toString();
        }
    }
}
