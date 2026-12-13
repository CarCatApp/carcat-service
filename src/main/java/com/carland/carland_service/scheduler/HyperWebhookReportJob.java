package com.carland.carland_service.scheduler;

import com.carland.carland_service.service.HyperWebhookReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * tr: Test cron-u 2 dəqiqədir. Prod hər gün 22:00 Bakı: 0 0 22 * * *.
 * en: The test cron is every 2 minutes. Production is 22:00 Baku: 0 0 22 * * *.
 */
@Component
@RequiredArgsConstructor
public class HyperWebhookReportJob {

    private final HyperWebhookReportService hyperWebhookReportService;

    @Scheduled(cron = "${carland.hyper-webhook-report.cron:0 */2 * * * *}", zone = "Asia/Baku")
    public void run() {
        hyperWebhookReportService.run();
    }
}
