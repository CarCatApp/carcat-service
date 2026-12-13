package com.carland.carland_service.reminder;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * tr: Çubuq onda bir ilə sıfırın arasındadırsa «yaxınlaşır». Sıfıra enib keçibsə yalnız «vaxtı çatıb».
 * Kilometraj hər dolu dövrdə bir dəfə gedir. Adam yazmayınca dövr irəliləyir.
 * en: Between the two percents the notice is "coming due". At or under the due percent only "due" is sent.
 * Mileage goes once per full period. The period keeps advancing until the driver writes a new reading.
 */
public final class ReminderNoticePlan {

    public enum Action {
        NONE,
        SOON,
        DUE
    }

    private ReminderNoticePlan() {
    }

    public static Action maintenance(Integer shown, int soonPercent, int duePercent, boolean soonOn, boolean dueOn) {
        if (shown == null) {
            return Action.NONE;
        }
        if (shown <= duePercent) {
            return dueOn ? Action.DUE : Action.NONE;
        }
        if (soonOn && shown <= soonPercent) {
            return Action.SOON;
        }
        return Action.NONE;
    }

    /**
     * tr: 0 = hələ vaxtı deyil. 1 = ilk 34 gün, 2 = sonrakı 34 gün. Hər rəqəm bir göndərişdir.
     * en: 0 means not due yet. 1 is the first window, 2 the next. Each number is one send.
     */
    public static int mileagePeriod(LocalDateTime anchor, LocalDateTime now, int intervalDays) {
        if (anchor == null || now == null || intervalDays < 1) {
            return 0;
        }
        long days = ChronoUnit.DAYS.between(anchor, now);
        if (days < intervalDays) {
            return 0;
        }
        long period = days / intervalDays;
        return period > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) period;
    }
}
