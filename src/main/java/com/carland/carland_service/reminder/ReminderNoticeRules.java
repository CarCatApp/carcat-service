package com.carland.carland_service.reminder;

import com.carland.carland_service.entity.ReminderNoticeSettings;

import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * tr: Xatırlatma ayarının yoxlaması. Boş dil yox. Yer tutan yalnız {part}, {car} və {plate}.
 * en: Checks reminder settings. No empty language. Placeholders are only {part}, {car} and {plate}.
 */
public final class ReminderNoticeRules {

    public static final int TITLE_MAX = 120;
    public static final int BODY_MAX = 500;

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([^{}]+)}");
    private static final Set<String> ALLOWED = Set.of("part", "car", "plate");

    private ReminderNoticeRules() {
    }

    public static void check(ReminderNoticeSettings row) {
        if (row.getSoonPercent() < 1 || row.getSoonPercent() > 99) {
            throw new IllegalArgumentException("Onda bir yüzdesi 1 ile 99 arasında olmalı.");
        }
        if (row.getDuePercent() < 0 || row.getDuePercent() > 98) {
            throw new IllegalArgumentException("Vakti geldi yüzdesi 0 ile 98 arasında olmalı.");
        }
        if (row.getSoonPercent() <= row.getDuePercent()) {
            throw new IllegalArgumentException("Onda bir yüzdesi, vakti geldi yüzdesinden büyük olmalı.");
        }
        if (row.getMileageIntervalDays() < 1 || row.getMileageIntervalDays() > 365) {
            throw new IllegalArgumentException("Gün sayısı 1 ile 365 arasında olmalı.");
        }
        requireText("Onda bir başlık AZ", row.getSoonTitleAz(), TITLE_MAX);
        requireText("Onda bir başlık EN", row.getSoonTitleEn(), TITLE_MAX);
        requireText("Onda bir başlık RU", row.getSoonTitleRu(), TITLE_MAX);
        requireText("Onda bir cümle AZ", row.getSoonBodyAz(), BODY_MAX);
        requireText("Onda bir cümle EN", row.getSoonBodyEn(), BODY_MAX);
        requireText("Onda bir cümle RU", row.getSoonBodyRu(), BODY_MAX);
        requireText("Vakti geldi başlık AZ", row.getDueTitleAz(), TITLE_MAX);
        requireText("Vakti geldi başlık EN", row.getDueTitleEn(), TITLE_MAX);
        requireText("Vakti geldi başlık RU", row.getDueTitleRu(), TITLE_MAX);
        requireText("Vakti geldi cümle AZ", row.getDueBodyAz(), BODY_MAX);
        requireText("Vakti geldi cümle EN", row.getDueBodyEn(), BODY_MAX);
        requireText("Vakti geldi cümle RU", row.getDueBodyRu(), BODY_MAX);
        requireText("Kilometre başlık AZ", row.getMileageTitleAz(), TITLE_MAX);
        requireText("Kilometre başlık EN", row.getMileageTitleEn(), TITLE_MAX);
        requireText("Kilometre başlık RU", row.getMileageTitleRu(), TITLE_MAX);
        requireText("Kilometre cümle AZ", row.getMileageBodyAz(), BODY_MAX);
        requireText("Kilometre cümle EN", row.getMileageBodyEn(), BODY_MAX);
        requireText("Kilometre cümle RU", row.getMileageBodyRu(), BODY_MAX);
    }

    private static void requireText(String label, String value, int max) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(label + " boş olamaz.");
        }
        if (value.length() > max) {
            throw new IllegalArgumentException(label + " en fazla " + max + " karakter.");
        }
        Matcher matcher = PLACEHOLDER.matcher(value);
        while (matcher.find()) {
            if (!ALLOWED.contains(matcher.group(1))) {
                throw new IllegalArgumentException(label + " yalnız {part}, {car} ve {plate} kullanabilir.");
            }
        }
    }
}
