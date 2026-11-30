package com.carland.carland_service.dto.booking;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * tr: Müşteri seen / reject / submit cevabı.
 * en: Customer seen / reject / submit response.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BookingFeedbackResponse {
    Long bookingId;
    Long bookingFeedbackId;
    /** sent, seen, rejected, submitted */
    String visibilityStatus;
    Boolean feedbackReacted;
    Integer rating;
    String note;
}
