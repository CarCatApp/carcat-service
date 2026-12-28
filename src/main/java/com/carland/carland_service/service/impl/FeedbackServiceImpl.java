package com.carland.carland_service.service.impl;

import com.carland.carland_service.dto.request.FeedbackRequest;
import com.carland.carland_service.dto.response.FeedbackResponse;
import com.carland.carland_service.entity.Feedback;
import com.carland.carland_service.entity.FeedbackPhoto;
import com.carland.carland_service.enums.FeedbackSuccessResponse;
import com.carland.carland_service.enums.FeedbackTypes;
import com.carland.carland_service.enums.MessagesLangValues;
import com.carland.carland_service.exceptions.MissingFieldException;
import com.carland.carland_service.repository.FeedbackPhotoRepository;
import com.carland.carland_service.repository.FeedbackRepository;
import com.carland.carland_service.service.FeedbackCreatedMailService;
import com.carland.carland_service.service.FeedbackService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.tika.Tika;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.stream.Stream;

/**
 * tr: Geri bildirim akışının implementasyonudur: geri bildirimi veritabanına kaydeder,
 *     görsel eki varsa feedback_photos'a yazar. Mail commitdən sonra rezervasiya siyahısına gedir.
 *     Mail xətası kaydı geri almır və müştəri xəta görmür.
 * en: Implementation of the feedback flow: persists the feedback and stores an image attachment
 *     in feedback_photos when present. Mail goes to the booking notify list after commit.
 *     A mail failure does not undo the row, and the customer sees no error.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FeedbackServiceImpl implements FeedbackService {

    private final FeedbackRepository feedbackRepository;
    private final FeedbackPhotoRepository feedbackPhotoRepository;
    private final FeedbackCreatedMailService feedbackCreatedMailService;

    /**
     * tr: Geri bildirimi kaydeder, ticket id üretir. Tip feedback/support/bug_report dışında ise
     *     MissingFieldException fırlatır. Görsel ek Tika ile doğrulanır ve feedback_photos'a yazılır.
     *     Mail commitdən sonra bir dəfə gedir.
     * en: Persists the feedback and generates a ticket id. Throws MissingFieldException when the type is
     *     not one of feedback/support/bug_report. Image attachments are Tika-checked and stored in
     *     feedback_photos. Mail is sent once, after commit.
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public FeedbackResponse pushFeedback(MultipartFile file, FeedbackRequest feedbackRequest, String phoneNumber,
            String userIdHeader, String acceptLanguage) {

        Feedback feedback = Feedback.builder()
                .type(feedbackRequest.getType())
                .subject(feedbackRequest.getSubject())
                .description(feedbackRequest.getDescription())
                .rating(feedbackRequest.getRating())
                .customerId(Long.valueOf(userIdHeader))
                .customerPhone(phoneNumber)
                .build();

        if (Stream.of(FeedbackTypes.feedback, FeedbackTypes.support, FeedbackTypes.bug_report)
                .noneMatch(e -> e.name().equalsIgnoreCase(feedbackRequest.getType()))) {
            throw new MissingFieldException(MessagesLangValues.MISSING_BODY.getMessageByLang(acceptLanguage));
        }

        feedback = feedbackRepository.save(feedback);
        byte[] photoBytes = readBytes(file);
        storeImageIfPresent(file, photoBytes, feedback.getFeedbackId());

        FeedbackCreatedMailService.Notice notice = new FeedbackCreatedMailService.Notice(
                feedback.getFeedbackId(),
                feedback.getType(),
                feedback.getSubject(),
                feedback.getDescription(),
                feedback.getRating(),
                feedback.getCustomerId(),
                feedback.getCustomerPhone(),
                feedback.getCreatedAt(),
                file == null ? null : file.getOriginalFilename(),
                photoBytes);
        mailAfterCommit(notice);

        return FeedbackResponse.builder()
                .ticketId(feedback.getFeedbackId())
                .message(FeedbackSuccessResponse.SUCCESS_MESSAGE.getMessageByLang(acceptLanguage))
                .estimatedResponseTime(FeedbackSuccessResponse.ESTIMATED_TIME.getMessageByLang(acceptLanguage))
                .build();
    }

    private void mailAfterCommit(FeedbackCreatedMailService.Notice notice) {
        Runnable send = () -> {
            try {
                feedbackCreatedMailService.send(notice);
            } catch (Exception ex) {
                log.warn("FEEDBACK_CREATED_MAIL_SKIP | id={} error={}",
                        notice.feedbackId(), ex.getClass().getSimpleName());
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send.run();
                }
            });
        } else {
            send.run();
        }
    }

    private static byte[] readBytes(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return null;
        }
        try {
            return file.getBytes();
        } catch (IOException ex) {
            throw new RuntimeException("Feedback photo could not be read", ex);
        }
    }

    private void storeImageIfPresent(MultipartFile file, byte[] bytes, Long feedbackId) {
        if (file == null || file.isEmpty() || bytes == null || bytes.length == 0) {
            return;
        }
        String original = file.getOriginalFilename();
        if (original != null && original.contains("..")) {
            log.warn("feedback photo skipped, path traversal in name, feedbackId={}", feedbackId);
            return;
        }
        String detectedType = new Tika().detect(bytes);
        if (detectedType == null || !detectedType.startsWith("image/")) {
            log.info("feedback attachment is not an image ({}), stored only on mail, feedbackId={}",
                    detectedType, feedbackId);
            return;
        }
        String fileType = detectedType.substring("image/".length());
        String fileName = (original == null || original.isBlank())
                ? ("feedback-" + feedbackId)
                : original.trim();
        if (fileName.length() > 255) {
            fileName = fileName.substring(0, 255);
        }
        feedbackPhotoRepository.save(FeedbackPhoto.builder()
                .feedbackId(feedbackId)
                .fileName(fileName)
                .fileType(fileType)
                .imageData(bytes)
                .build());
    }
}
