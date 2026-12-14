package com.carland.carland_service.reminder;

import java.util.List;

/**
 * tr: Test alıcıları yalnız bu user id-lərdir: 53, 54, 55, 92, 93.
 *     Prod keçidi bu siyahını götürür və bütün aktiv istifadəçiləri seçir.
 * en: Test recipients are only these user ids: 53, 54, 55, 92, 93.
 *     The prod switch drops this list and selects every active user.
 */
public final class ReminderNoticeAudience {

    public static final List<Long> USER_IDS = List.of(53L, 54L, 55L, 92L, 93L);

    private ReminderNoticeAudience() {
    }

    public static boolean allowed(Long userId) {
        return userId != null && USER_IDS.contains(userId);
    }
}
