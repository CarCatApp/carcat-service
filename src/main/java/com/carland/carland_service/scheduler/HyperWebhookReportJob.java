package com.carland.carland_service.scheduler;

import com.carland.carland_service.service.HyperWebhookReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * tr: Hər gün 21:58, Asia/Baku.
 * en: Every day at 21:58, Asia/Baku.
 */
@Component
@RequiredArgsConstructor
public class HyperWebhookReportJob {

    private final HyperWebhookReportService hyperWebhookReportService;

    @Scheduled(cron = "${carland.hyper-webhook-report.cron:0 58 21 * * *}", zone = "Asia/Baku")
    public void run() {
        hyperWebhookReportService.run();
    }
}
