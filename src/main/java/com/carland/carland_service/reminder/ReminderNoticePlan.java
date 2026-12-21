package com.carland.carland_service.reminder;

import com.carland.carland_service.enums.PercentageStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * tr: Yalnız real çubuq sayılır. Boş növbəti km 0 deyil. İkisi varsa kiçik olan.
 *     1..eşik «yaxınlaşır». Gerçək 0 «vaxtı çatıb».
 * en: Only a real bar counts. An empty next km is not zero. Two bars use the smaller.
 *     1 through the threshold is "coming due". A real 0 is "due".
 */
public final class ReminderNoticePlan {

    public enum Action {
        NONE,
        SOON,
        DUE
    }

    private ReminderNoticePlan() {
    }

    /**
     * tr: Baxım push-u yalnız müştəri və ya partner yazanda. CREATED və boş status getmir.
     * en: A maintenance push goes only after a customer or partner write. CREATED and a blank status stay silent.
     */
    public static boolean maintenanceAllowed(String storedStatus) {
        return PercentageStatus.fromStored(storedStatus).isManuallySet();
    }

    public static Action maintenance(Integer shown, int soonPercent, int duePercent, boolean soonOn, boolean dueOn) {
        if (shown == null) {
            return Action.NONE;
        }
        if (shown <= 0) {
            return dueOn ? Action.DUE : Action.NONE;
        }
        if (soonOn && shown <= soonPercent) {
            return Action.SOON;
        }
        return Action.NONE;
    }

    /**
     * tr: Növbəti km son km-dən böyükdürsə km çubuğu var. Növbəti tarix son tarixdən sonradırsa tarix çubuğu var.
     *     Biri yoxdursa o biri. İkisi varsa kiçik olan. Heç biri yoxdursa null.
     * en: A km bar exists when next km is above last km. A date bar exists when next date is after last date.
     *     One missing bar leaves the other. Two bars use the smaller. Neither means null.
     */
    public static Integer shown(Integer lastKm, Integer nextKm, Long mileage,
                                LocalDate lastDate, LocalDate nextDate, LocalDate today) {
        Integer km = kmPercent(lastKm, nextKm, mileage);
        Integer date = datePercent(lastDate, nextDate, today);
        if (km == null) {
            return date;
        }
        if (date == null) {
            return km;
        }
        return Math.min(km, date);
    }

    static Integer kmPercent(Integer lastKm, Integer nextKm, Long mileage) {
        if (lastKm == null || nextKm == null || mileage == null || nextKm <= lastKm) {
            return null;
        }
        long total = (long) nextKm - lastKm;
        long remaining = (long) nextKm - mileage;
        int pct = (int) Math.round((remaining * 100.0) / total);
        return Math.max(0, Math.min(100, pct));
    }

    static Integer datePercent(LocalDate last, LocalDate next, LocalDate today) {
        if (last == null || next == null || today == null || !next.isAfter(last)) {
            return null;
        }
        long total = next.toEpochDay() - last.toEpochDay();
        long remaining = Math.max(next.toEpochDay() - today.toEpochDay(), 0);
        int pct = (int) Math.round((remaining * 100.0) / total);
        return Math.max(0, Math.min(100, pct));
    }

    /**
     * tr: 0 = hələ vaxtı deyil. 1 = ilk dövr, 2 = sonrakı. Gün sayı panelden gəlir. Hər rəqəm bir göndərişdir.
     * en: 0 means not due yet. 1 is the first window, 2 the next. The day count comes from the panel. Each number is one send.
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
