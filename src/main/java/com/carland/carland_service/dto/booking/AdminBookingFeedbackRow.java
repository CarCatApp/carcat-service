package com.carland.carland_service.dto.booking;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminBookingFeedbackRow {
    Long id;
    String visibilityStatus;
    String rating;
    String note;
    String ref;
    String appointment;
    String completedAt;
    String reactedAt;
    String branchName;
    String partnerName;
    String name;
    String surname;
    String phone;
    String vin;
}
