package com.carland.carland_service.service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;

/**
 * tr: Bakım bitiş saati Bakü'de, 24 saat. Boş veya geçmiş bitişte Retry-After 300.
 * en: Maintenance end is Asia/Baku, 24-hour. A missing or past end uses Retry-After 300.
 */
public final class MaintenanceClock {

    public static final ZoneId BAKU = ZoneId.of("Asia/Baku");
    public static final long DEFAULT_RETRY_SECONDS = 300;

    private static final DateTimeFormatter ISO = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");

    private MaintenanceClock() {
    }

    public static String language(String header) {
        if (header == null || header.isBlank()) {
            return "az";
        }
        String value = header.trim().toLowerCase(Locale.ROOT);
        int comma = value.indexOf(',');
        if (comma > 0) {
            value = value.substring(0, comma).trim();
        }
        int semi = value.indexOf(';');
        if (semi > 0) {
            value = value.substring(0, semi).trim();
        }
        int dash = value.indexOf('-');
        if (dash > 0) {
            value = value.substring(0, dash);
        }
        return "en".equals(value) ? "en" : "az";
    }

    public static OffsetDateTime baku(String date, String time) {
        if (date == null || !date.matches("\\d{4}-\\d{2}-\\d{2}")) {
            throw new IllegalArgumentException("Bitiş günü geçersiz");
        }
        if (time == null || !time.matches("(?:[01]\\d|2[0-3]):[0-5]\\d")) {
            throw new IllegalArgumentException("Bitiş saati 24 saat olmalı (00:00–23:59)");
        }
        try {
            LocalDate day = LocalDate.parse(date);
            LocalTime clock = LocalTime.parse(time);
            return ZonedDateTime.of(day, clock, BAKU).toOffsetDateTime();
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("Bitiş günü geçersiz");
        }
    }

    public static OffsetDateTime parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String text = raw.trim();
        try {
            return OffsetDateTime.parse(text).atZoneSameInstant(BAKU).toOffsetDateTime();
        } catch (DateTimeParseException ignored) {
            try {
                return LocalDateTime.parse(text).atZone(BAKU).toOffsetDateTime();
            } catch (DateTimeParseException ex) {
                throw new IllegalArgumentException("Bitiş saati geçersiz");
            }
        }
    }

    public static String iso(OffsetDateTime time) {
        if (time == null) {
            return null;
        }
        return ISO.format(time.atZoneSameInstant(BAKU));
    }

    public static String date(OffsetDateTime time) {
        if (time == null) {
            return "";
        }
        return time.atZoneSameInstant(BAKU).toLocalDate().toString();
    }

    public static String clock(OffsetDateTime time) {
        if (time == null) {
            return "";
        }
        return CLOCK.format(time.atZoneSameInstant(BAKU));
    }

    public static long retryAfter(OffsetDateTime end, Instant now) {
        if (end == null || now == null) {
            return DEFAULT_RETRY_SECONDS;
        }
        long seconds = Duration.between(now, end.toInstant()).getSeconds();
        return seconds > 0 ? seconds : DEFAULT_RETRY_SECONDS;
    }
}
