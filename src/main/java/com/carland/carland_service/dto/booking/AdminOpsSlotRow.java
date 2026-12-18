package com.carland.carland_service.dto.booking;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminOpsSlotRow {
    String partnerName;
    String branchName;
    String day;
    String start;
    String end;
    Integer capacity;
    int booked;
    String status;
    String service;
    String dayHidden;
}
