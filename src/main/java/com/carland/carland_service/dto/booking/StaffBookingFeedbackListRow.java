package com.carland.carland_service.dto.booking;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * tr: Partner rəy siyahısının bir sətri. Saatlar Asia/Baku, 24 saat.
 * en: One row of the partner feedback list. Clocks are Asia/Baku, 24-hour.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StaffBookingFeedbackListRow {
    Long bookingId;
    String ref;
    Long bookingFeedbackId;
    /** sent, seen, rejected, submitted */
    String visibilityStatus;
    Integer rating;
    String note;
    /** dd.MM.yyyy HH:mm */
    String createdAt;
    /** dd.MM.yyyy HH:mm */
    String reactedAt;
    String customerName;
    Long branchId;
    String branchName;
    /** dd.MM.yyyy HH:mm */
    String appointment;
}
