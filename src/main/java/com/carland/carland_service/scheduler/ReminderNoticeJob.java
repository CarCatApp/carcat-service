package com.carland.carland_service.scheduler;

import com.carland.carland_service.service.ReminderNoticeJobService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * tr: Üç xatırlatma. Test cron-u 3 dəqiqədir. Prod günorta: 0 0 12 * * *.
 * en: Three reminders. The test cron is every 3 minutes. Production noon: 0 0 12 * * *.
 */
@Component
@RequiredArgsConstructor
public class ReminderNoticeJob {

    private final ReminderNoticeJobService reminderNoticeJobService;

    @Scheduled(cron = "${carland.reminder-notices.cron:0 */3 * * * *}", zone = "Asia/Baku")
    public void mileage() {
        reminderNoticeJobService.mileage();
    }

    @Scheduled(cron = "${carland.reminder-notices.cron:0 */3 * * * *}", zone = "Asia/Baku")
    public void soon() {
        reminderNoticeJobService.soon();
    }

    @Scheduled(cron = "${carland.reminder-notices.cron:0 */3 * * * *}", zone = "Asia/Baku")
    public void due() {
        reminderNoticeJobService.due();
    }
}
