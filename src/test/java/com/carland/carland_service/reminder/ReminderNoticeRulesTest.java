package com.carland.carland_service.reminder;

import com.carland.carland_service.entity.ReminderNoticeSettings;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReminderNoticeRulesTest {

    @Test
    void acceptsTheDefaultShape() {
        ReminderNoticeRules.check(sample());
    }

    @Test
    void rejectsAnEmptyLanguage() {
        ReminderNoticeSettings row = sample();
        row.setSoonBodyRu("  ");
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> ReminderNoticeRules.check(row));
        assertTrue(ex.getMessage().contains("boş"));
    }

    @Test
    void rejectsASoonPercentThatIsNotAboveDue() {
        ReminderNoticeSettings row = sample();
        row.setSoonPercent(5);
        row.setDuePercent(5);
        assertThrows(IllegalArgumentException.class, () -> ReminderNoticeRules.check(row));
    }

    @Test
    void rejectsAnUnknownPlaceholder() {
        ReminderNoticeSettings row = sample();
        row.setMileageBodyAz("{foo} yazın");
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> ReminderNoticeRules.check(row));
        assertTrue(ex.getMessage().contains("{part}"));
    }

    @Test
    void acceptsPlatePlaceholder() {
        ReminderNoticeSettings row = sample();
        row.setSoonBodyAz("{part} {car} {plate}");
        row.setDueBodyEn("{car} {plate}");
        row.setMileageBodyRu("{plate}");
        ReminderNoticeRules.check(row);
    }

    private static ReminderNoticeSettings sample() {
        return ReminderNoticeSettings.builder()
                .soonPercent(10)
                .duePercent(0)
                .mileageIntervalDays(34)
                .soonTitleAz("az").soonTitleEn("en").soonTitleRu("ru")
                .soonBodyAz("{part} {car} {plate}").soonBodyEn("{part}").soonBodyRu("ru")
                .dueTitleAz("az").dueTitleEn("en").dueTitleRu("ru")
                .dueBodyAz("az").dueBodyEn("en").dueBodyRu("ru")
                .mileageTitleAz("az").mileageTitleEn("en").mileageTitleRu("ru")
                .mileageBodyAz("{car}").mileageBodyEn("en").mileageBodyRu("ru")
                .build();
    }
}
