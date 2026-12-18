package com.carland.carland_service.service;

import com.carland.carland_service.repository.BookingMessageRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * tr: Her gün Bakü 03:40. Gönderilişinden 1 yıl geçmiş sohbet satırlarını ve dosyalarını siler.
 *     Müşteri ve şube tarafında aynı satır kalkar. Daha yenisi kalır.
 * en: Daily at 03:40 Baku. Deletes chat rows and files older than one year.
 *     The same row leaves both the customer and the branch. Newer rows stay.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ChatMessageRetentionJob {

    private final BookingMessageRepository messageRepository;

    @Scheduled(cron = "0 40 3 * * *", zone = "Asia/Baku")
    @Transactional
    public void purge() {
        try {
            OffsetDateTime cutoff = OffsetDateTime.now(ZoneOffset.UTC).minusYears(1);
            int uploads = messageRepository.deleteUploadsOlderThan(cutoff);
            int messages = messageRepository.deleteMessagesOlderThan(cutoff);
            log.info("chat retention removed messages={} uploads={}", messages, uploads);
        } catch (RuntimeException ex) {
            log.warn("chat retention failed: {}", ex.getClass().getSimpleName());
        }
    }
}
