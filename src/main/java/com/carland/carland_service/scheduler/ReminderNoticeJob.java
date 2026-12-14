package com.carland.carland_service.scheduler;

import com.carland.carland_service.service.ReminderNoticeJobService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * tr: Gündə bir, Bakı 12:00. Əvvəl kilometr, sonra faiz, sonra vaxtı çatıb.
 *     Test alıcıları job servisində qalır. Prod keçidi yalnız həmin filtrdir.
 * en: Once a day, 12:00 Baku. Mileage, then the percent, then due.
 *     Test recipients stay in the job service. The prod switch is only that filter.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReminderNoticeJob {

    private final ReminderNoticeJobService reminderNoticeJobService;

    @Scheduled(cron = "0 0 12 * * *", zone = "Asia/Baku")
    public void daily() {
        run("mileage", reminderNoticeJobService::mileage);
        run("soon", reminderNoticeJobService::soon);
        run("due", reminderNoticeJobService::due);
    }

    private void run(String name, Runnable job) {
        try {
            job.run();
        } catch (RuntimeException ex) {
            log.error("reminder {} failed {}", name, ex.getClass().getSimpleName());
        }
    }
}
