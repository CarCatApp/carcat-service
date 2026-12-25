package com.carland.carland_service.service;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * tr: Push şablonunu müşteri adı, marka ve model ile doldurur. Excel yok.
 * en: Fills a push template from the customer name, brand, and model. No Excel.
 */
public final class PushCopyFill {

    static final String DEFAULT_NAME = "Hörmətli müştəri";
    private static final Pattern TOKEN = Pattern.compile("\\{(ad|soyad|marka|model|telefon)(?:\\|([^}]*))?\\}");
    private static final Locale AZ = Locale.forLanguageTag("az");

    private PushCopyFill() {
    }

    public static boolean needsFill(String... texts) {
        if (texts == null) {
            return false;
        }
        for (String text : texts) {
            if (text != null && TOKEN.matcher(text).find()) {
                return true;
            }
        }
        return false;
    }

    public static String fill(String template, Values values) {
        if (template == null || template.isEmpty()) {
            return template == null ? "" : template;
        }
        Values safe = values == null ? Values.empty() : values;
        Matcher matcher = TOKEN.matcher(template);
        StringBuffer out = new StringBuffer();
        while (matcher.find()) {
            String key = matcher.group(1);
            String fallback = matcher.group(2);
            String raw = switch (key) {
                case "ad" -> safe.name();
                case "soyad" -> safe.surname();
                case "marka" -> safe.brand();
                case "model" -> safe.model();
                case "telefon" -> safe.phone();
                default -> "";
            };
            String value = present(raw) ? raw.trim() : fallbackOrDefault(key, fallback);
            if ("ad".equals(key) || "soyad".equals(key)) {
                value = capitalize(value);
            }
            matcher.appendReplacement(out, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    static String capitalize(String value) {
        if (!present(value)) {
            return value == null ? "" : value;
        }
        String trimmed = value.trim().toLowerCase(AZ);
        return trimmed.substring(0, 1).toUpperCase(AZ) + trimmed.substring(1);
    }

    private static String fallbackOrDefault(String key, String fallback) {
        if (fallback != null) {
            return fallback;
        }
        return "ad".equals(key) ? DEFAULT_NAME : "";
    }

    private static boolean present(String value) {
        return value != null && !value.isBlank();
    }

    public record Values(String name, String surname, String brand, String model, String phone) {
        static Values empty() {
            return new Values(null, null, null, null, null);
        }
    }
}
