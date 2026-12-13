package com.carland.carland_service.reminder;

import java.text.Normalizer;
import java.util.Locale;

/**
 * tr: Test alıcıları. Ceyhun Abdullayev, Aziz Niftalizade, İsmayıl Bəşirov.
 * en: Test recipients. Ceyhun Abdullayev, Aziz Niftalizade, İsmayıl Bəşirov.
 */
public final class ReminderNoticeAudience {

    private ReminderNoticeAudience() {
    }

    public static boolean allowed(String name, String surname) {
        String first = fold(name);
        String last = fold(surname);
        if (last.equals("abdullayev") && (first.equals("ceyhun") || first.equals("jeyhun"))) {
            return true;
        }
        if (first.equals("aziz") && (last.equals("niftalizade") || last.equals("niftalizada"))) {
            return true;
        }
        return (first.equals("ismayil") || first.equals("ismail"))
                && (last.equals("besirov") || last.equals("besirova") || last.equals("bashirov"));
    }

    static String fold(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String value = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
        return value
                .replace('ə', 'e')
                .replace('ı', 'i')
                .replace('ş', 's')
                .replace('ğ', 'g')
                .replace('ö', 'o')
                .replace('ü', 'u')
                .replace('ç', 'c');
    }
}
