package com.carland.carland_service.service;

import com.carland.carland_service.entity.DeviceToken;
import com.carland.carland_service.entity.Notification;
import com.carland.carland_service.entity.PushCampaign;
import com.carland.carland_service.repository.NotificationRepository;
import com.carland.carland_service.repository.PushCampaignRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * tr: Kuyruğa alınan admin push kampanyasını dil gruplarına ayırıp FCM multicast (500) ile işler.
 * en: Processes a queued admin push campaign by language group via FCM multicast (500).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PushCampaignWorker {

    static final int FCM_MULTICAST_LIMIT = 500;

    private final PushCampaignRepository pushCampaignRepository;
    private final AdminPushCampaignService adminPushCampaignService;
    private final PushNotificationService pushNotificationService;
    private final NotificationRepository notificationRepository;
    private final PushPayloadTemplateService pushPayloadTemplateService;

    @Async("pushCampaignExecutor")
    public void run(Long campaignId) {
        try {
            process(campaignId);
        } catch (Exception e) {
            log.error("Push campaign failed id={}", campaignId, e);
            markFailed(campaignId, e.getMessage());
        }
    }

    private void process(Long campaignId) {
        PushCampaign campaign = pushCampaignRepository.findById(campaignId).orElse(null);
        if (campaign == null) {
            log.error("Push campaign missing id={}", campaignId);
            return;
        }
        campaign.setStatus(PushCampaign.SENDING);
        campaign.setStartedAt(LocalDateTime.now());
        pushCampaignRepository.save(campaign);

        List<AdminPushCampaignService.AudienceRow> audience = adminPushCampaignService.loadAudience(campaign).stream()
                .filter(row -> row.deviceToken() != null
                        && row.deviceToken().getDeviceToken() != null
                        && !row.deviceToken().getDeviceToken().isBlank())
                .toList();
        campaign.setAudienceCount(audience.size());
        pushCampaignRepository.save(campaign);

        if (audience.isEmpty()) {
            campaign.setStatus(PushCampaign.COMPLETED);
            campaign.setFinishedAt(LocalDateTime.now());
            pushCampaignRepository.save(campaign);
            return;
        }

        Set<Long> userIds = new LinkedHashSet<>();
        for (AdminPushCampaignService.AudienceRow row : audience) {
            if (row.deviceToken().getUserId() != null) {
                userIds.add(row.deviceToken().getUserId());
            }
        }
        pushPayloadTemplateService.assignPromo(userIds, campaign.getPromoId(), campaign.getPromoCode());
        Map<String, String> data = PushPayloadData.of(campaign);

        int success = 0;
        int failed = 0;

        if (AdminPushCampaignService.personalized(campaign)) {
            List<Notification> inbox = new ArrayList<>();
            for (AdminPushCampaignService.AudienceRow row : audience) {
                String title = AdminPushCampaignService.filledTitle(campaign, row);
                String body = AdminPushCampaignService.filledBody(campaign, row);
                boolean ok;
                try {
                    pushNotificationService.send(title, body, row.deviceToken().getDeviceToken(), data);
                    ok = true;
                } catch (Exception e) {
                    log.warn("Personalized push failed campaignId={} userId={}",
                            campaignId, row.deviceToken().getUserId(), e);
                    ok = false;
                }
                if (ok) {
                    success++;
                    Notification inboxRow = inboxRow(campaign, row, title, body);
                    if (inboxRow != null) {
                        inbox.add(inboxRow);
                    }
                } else {
                    failed++;
                }
                campaign.setSuccessCount(success);
                campaign.setFailedCount(failed);
                pushCampaignRepository.save(campaign);
            }
            if (!inbox.isEmpty()) {
                notificationRepository.saveAll(inbox);
            }
        } else {
        Map<String, List<AdminPushCampaignService.AudienceRow>> byLang = new LinkedHashMap<>();
        for (AdminPushCampaignService.AudienceRow row : audience) {
            String lang = row.lang() == null || row.lang().isBlank() ? "az" : row.lang();
            byLang.computeIfAbsent(lang, ignored -> new ArrayList<>()).add(row);
        }

        for (Map.Entry<String, List<AdminPushCampaignService.AudienceRow>> entry : byLang.entrySet()) {
            String title = AdminPushCampaignService.titleFor(campaign, entry.getKey());
            String body = AdminPushCampaignService.bodyFor(campaign, entry.getKey());
            List<AdminPushCampaignService.AudienceRow> group = entry.getValue();

            for (int from = 0; from < group.size(); from += FCM_MULTICAST_LIMIT) {
                int to = Math.min(from + FCM_MULTICAST_LIMIT, group.size());
                List<AdminPushCampaignService.AudienceRow> slice = group.subList(from, to);
                List<String> tokens = slice.stream()
                        .map(AdminPushCampaignService.AudienceRow::deviceToken)
                        .map(DeviceToken::getDeviceToken)
                        .toList();
                List<Boolean> results;
                try {
                    results = pushNotificationService.sendEachForMulticast(title, body, tokens, data);
                } catch (Exception e) {
                    log.error("Multicast batch failed campaignId={} lang={} from={} to={}",
                            campaignId, entry.getKey(), from, to, e);
                    failed += slice.size();
                    campaign.setFailedCount(failed);
                    pushCampaignRepository.save(campaign);
                    continue;
                }
                List<Notification> inbox = new ArrayList<>();
                for (int i = 0; i < slice.size(); i++) {
                    boolean ok = i < results.size() && Boolean.TRUE.equals(results.get(i));
                    if (ok) {
                        success++;
                        Notification inboxRow = inboxRow(campaign, slice.get(i), title, body);
                        if (inboxRow != null) {
                            inbox.add(inboxRow);
                        }
                    } else {
                        failed++;
                    }
                }
                if (!inbox.isEmpty()) {
                    notificationRepository.saveAll(inbox);
                }
                campaign.setSuccessCount(success);
                campaign.setFailedCount(failed);
                pushCampaignRepository.save(campaign);
            }
        }
        }

        campaign.setStatus(PushCampaign.COMPLETED);
        campaign.setFinishedAt(LocalDateTime.now());
        pushCampaignRepository.save(campaign);
        log.info("Push campaign done id={} success={} failed={}", campaignId, success, failed);
    }

    private static Notification inboxRow(PushCampaign campaign, AdminPushCampaignService.AudienceRow row,
                                         String title, String body) {
        if (row.deviceToken() == null || row.deviceToken().getUserId() == null) {
            return null;
        }
        OffsetDateTime createdAt = Notification.nowLocal();
        return Notification.builder()
                .created(createdAt.toLocalDate())
                .createdAt(createdAt)
                .customerId(row.deviceToken().getUserId())
                .notificationText(body)
                .title(title)
                .status("ACTIVE")
                .isRead(false)
                .type(campaign.getPayloadType() == null ? "BULK" : campaign.getPayloadType())
                .contractVersion(campaign.getPayloadV())
                .screen(campaign.getPayloadScreen())
                .build();
    }

    private void markFailed(Long campaignId, String message) {
        pushCampaignRepository.findById(campaignId).ifPresent(campaign -> {
            campaign.setStatus(PushCampaign.FAILED);
            campaign.setFinishedAt(LocalDateTime.now());
            if (message != null && !message.isBlank()) {
                campaign.setErrorMessage(message.length() > 512 ? message.substring(0, 512) : message);
            }
            pushCampaignRepository.save(campaign);
        });
    }
}
