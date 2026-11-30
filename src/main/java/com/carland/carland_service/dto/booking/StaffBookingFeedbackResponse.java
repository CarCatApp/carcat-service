package com.carland.carland_service.dto.booking;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * tr: Partner panel. Satır yoksa feedback alanları boş. Saatler Asia/Baku, 24 saat.
 * en: Partner panel. Feedback fields are empty when there is no row. Clocks are Asia/Baku, 24-hour.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StaffBookingFeedbackResponse {
    Long bookingId;
    String ref;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    Long bookingFeedbackId;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    String visibilityStatus;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    Integer rating;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    String note;
    /** dd.MM.yyyy HH:mm */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    String createdAt;
    /** dd.MM.yyyy HH:mm */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    String reactedAt;
}
