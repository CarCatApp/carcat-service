package com.carland.carland_service.service;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * tr: Push şablonunu sütun değerleriyle doldurur. Excel satırı veya müşteri/araç alanları.
 * en: Fills a push template from column values. Excel row or customer/car fields.
 */
public final class PushCopyFill {

    static final String DEFAULT_NAME = "Hörmətli müştəri";
    private static final Pattern TOKEN = Pattern.compile("\\{([^{}|]+)(?:\\|([^}]*))?\\}");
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
        return fill(template, mapOf(values));
    }

    public static String fill(String template, Map<String, String> values) {
        if (template == null || template.isEmpty()) {
            return template == null ? "" : template;
        }
        Map<String, String> safe = values == null ? Map.of() : values;
        Matcher matcher = TOKEN.matcher(template);
        StringBuffer out = new StringBuffer();
        while (matcher.find()) {
            String key = normalizeKey(matcher.group(1));
            String fallback = matcher.group(2);
            String raw = lookup(safe, key);
            String value;
            if (present(raw)) {
                value = raw.trim();
                if (nameKey(key)) {
                    value = capitalize(value);
                }
            } else {
                value = fallbackOrDefault(key, fallback);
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
        StringBuilder out = new StringBuilder(trimmed.length());
        boolean cap = true;
        for (int i = 0; i < trimmed.length(); i++) {
            char ch = trimmed.charAt(i);
            if (Character.isWhitespace(ch) || ch == '-') {
                out.append(ch);
                cap = true;
                continue;
            }
            out.append(cap ? String.valueOf(ch).toUpperCase(AZ) : ch);
            cap = false;
        }
        return out.toString();
    }

    static Map<String, String> mapOf(Values values) {
        Values safe = values == null ? Values.empty() : values;
        Map<String, String> map = new LinkedHashMap<>();
        put(map, "ad", safe.name());
        put(map, "soyad", safe.surname());
        put(map, "marka", safe.brand());
        put(map, "model", safe.model());
        put(map, "telefon", safe.phone());
        return map;
    }

    private static String lookup(Map<String, String> values, String key) {
        if (values.containsKey(key)) {
            return values.get(key);
        }
        String alias = aliasOf(key);
        return alias == null ? null : values.get(alias);
    }

    private static String aliasOf(String key) {
        return switch (key) {
            case "name" -> "ad";
            case "surname" -> "soyad";
            case "brand" -> "marka";
            case "phone", "telefonnomresi", "nömrə", "nomre" -> "telefon";
            default -> null;
        };
    }

    private static boolean nameKey(String key) {
        return "ad".equals(key) || "soyad".equals(key) || "name".equals(key) || "surname".equals(key);
    }

    static String normalizeKey(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.trim().toLowerCase(Locale.ROOT).replace(" ", "").replace("_", "").replace("-", "");
    }

    private static String fallbackOrDefault(String key, String fallback) {
        if (fallback != null) {
            return fallback;
        }
        return nameKey(key) && ("ad".equals(key) || "name".equals(key)) ? DEFAULT_NAME : "";
    }

    private static boolean present(String value) {
        return value != null && !value.isBlank();
    }

    private static void put(Map<String, String> map, String key, String value) {
        if (value != null) {
            map.put(key, value);
        }
    }

    public record Values(String name, String surname, String brand, String model, String phone) {
        static Values empty() {
            return new Values(null, null, null, null, null);
        }
    }
}
