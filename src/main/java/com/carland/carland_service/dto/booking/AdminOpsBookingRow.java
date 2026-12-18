package com.carland.carland_service.dto.booking;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminOpsBookingRow {
    String ref;
    String status;
    String day;
    String start;
    String end;
    String vin;
    String plate;
    String firstName;
    String lastName;
    String phone;
    String partnerName;
    String branchName;
    String createdAt;
}
