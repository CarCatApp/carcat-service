package com.carland.carland_service.dto.booking;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminOpsChatRow {
    String ref;
    String partnerName;
    String branchName;
    String customerName;
    String phone;
    String preview;
    long unread;
    String at;
}
