package com.carland.carland_service.reminder;

import java.util.List;

/**
 * tr: Test alıcıları yalnız bu user id-lərdir: 53, 54, 55, 92, 93.
 * en: Test recipients are only these user ids: 53, 54, 55, 92, 93.
 */
public final class ReminderNoticeAudience {

    public static final List<Long> USER_IDS = List.of(53L, 54L, 55L, 92L, 93L);

    private ReminderNoticeAudience() {
    }

    public static boolean allowed(Long userId) {
        return userId != null && USER_IDS.contains(userId);
    }
}
