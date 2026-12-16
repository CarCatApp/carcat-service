package com.carland.carland_service.digitalhistory;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/**
 * tr: PDF adı {@code CarCat_<Marka>_<Model>_<YYYY-MM-DD>.pdf}. Azərbaycan hərfləri latın olur.
 * en: PDF name {@code CarCat_<Make>_<Model>_<YYYY-MM-DD>.pdf}. Azerbaijani letters become Latin.
 */
public final class DigitalHistoryFiles {

    private static final ZoneId BAKU = ZoneId.of("Asia/Baku");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final int PART_MAX = 40;

    private DigitalHistoryFiles() {
    }

    public static String contentDisposition(DigitalHistoryReport report) {
        String name = filename(report.brand(), report.model(), generatedOn(report));
        return "attachment; filename=\"" + name + "\"";
    }

    static String filename(String brand, String model, LocalDate date) {
        String make = slug(brand);
        String name = slug(model);
        String day = (date == null ? LocalDate.now(BAKU) : date).format(DateTimeFormatter.ISO_LOCAL_DATE);
        StringBuilder body = new StringBuilder("CarCat");
        if (!make.isEmpty()) {
            body.append('_').append(make);
        }
        if (!name.isEmpty()) {
            body.append('_').append(name);
        }
        body.append('_').append(day);
        return body + ".pdf";
    }

    private static LocalDate generatedOn(DigitalHistoryReport report) {
        if (report != null && report.generatedOn() != null && !report.generatedOn().isBlank()) {
            try {
                return LocalDate.parse(report.generatedOn().trim(), DAY);
            } catch (DateTimeParseException ignored) {
                // gün oxunmursa Bakı bu günü
            }
        }
        return LocalDate.now(BAKU);
    }

    static String slug(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < raw.length(); ) {
            int cp = raw.codePointAt(i);
            i += Character.charCount(cp);
            String mapped = latin(cp);
            if (mapped != null) {
                out.append(mapped);
                continue;
            }
            if (cp == ' ' || cp == '\t' || cp == '\n' || cp == '\r') {
                out.append('_');
                continue;
            }
            if (cp <= 127 && (Character.isLetterOrDigit(cp) || cp == '-' || cp == '_')) {
                out.append((char) cp);
            }
        }
        String collapsed = out.toString().replaceAll("_+", "_");
        int start = 0;
        int end = collapsed.length();
        while (start < end && collapsed.charAt(start) == '_') {
            start++;
        }
        while (end > start && collapsed.charAt(end - 1) == '_') {
            end--;
        }
        collapsed = collapsed.substring(start, end);
        if (collapsed.length() > PART_MAX) {
            collapsed = collapsed.substring(0, PART_MAX);
            while (collapsed.endsWith("_") || collapsed.endsWith("-")) {
                collapsed = collapsed.substring(0, collapsed.length() - 1);
            }
        }
        return collapsed;
    }

    private static String latin(int cp) {
        return switch (cp) {
            case 'ə' -> "e";
            case 'Ə' -> "E";
            case 'ı' -> "i";
            case 'İ' -> "I";
            case 'ö' -> "o";
            case 'Ö' -> "O";
            case 'ü' -> "u";
            case 'Ü' -> "U";
            case 'ğ' -> "g";
            case 'Ğ' -> "G";
            case 'ş' -> "s";
            case 'Ş' -> "S";
            case 'ç' -> "c";
            case 'Ç' -> "C";
            default -> null;
        };
    }
}
