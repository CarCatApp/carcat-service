package com.carland.carland_service.scheduler;

import com.carland.carland_service.service.ReminderNoticeJobService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * tr: Test. Hər 90 saniyə. Əvvəl kilometr, 30 saniyə sonra faiz, 30 saniyə sonra vaxtı çatıb.
 * en: Test. Every 90 seconds. Mileage first, the percent 30 seconds later, due 30 seconds after that.
 */
@Component
@RequiredArgsConstructor
public class ReminderNoticeJob {

    private final ReminderNoticeJobService reminderNoticeJobService;

    @Scheduled(fixedRate = 90_000, initialDelay = 0)
    public void mileage() {
        reminderNoticeJobService.mileage();
    }

    @Scheduled(fixedRate = 90_000, initialDelay = 30_000)
    public void soon() {
        reminderNoticeJobService.soon();
    }

    @Scheduled(fixedRate = 90_000, initialDelay = 60_000)
    public void due() {
        reminderNoticeJobService.due();
    }
}
