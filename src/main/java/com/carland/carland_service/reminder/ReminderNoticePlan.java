package com.carland.carland_service.reminder;

/**
 * tr: Çubuq onda bir ilə sıfırın arasındadırsa «yaxınlaşır». Sıfıra enib keçibsə yalnız «vaxtı çatıb».
 * en: Between the two percents the notice is "coming due". At or under the due percent only "due" is sent.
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
}
