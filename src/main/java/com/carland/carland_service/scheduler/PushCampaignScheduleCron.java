package com.carland.carland_service.scheduler;

import com.carland.carland_service.service.AdminPushCampaignService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * tr: Saati gelen admin push kampanyasını kuyruğa alır.
 * en: Queues an admin push campaign when its scheduled time arrives.
 */
@Component
@RequiredArgsConstructor
public class PushCampaignScheduleCron {

    private final AdminPushCampaignService adminPushCampaignService;

    @Scheduled(fixedDelay = 30_000)
    public void releaseDue() {
        adminPushCampaignService.releaseDue();
    }
}
