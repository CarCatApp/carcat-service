package com.carland.carland_service.dto.response;

import lombok.Builder;
import lombok.Value;

/**
 * tr: Admin formunun gördüğü bakım kaydı. endDate ve endTime Bakü, 24 saat.
 * en: Maintenance row for the admin form. endDate and endTime are Asia/Baku, 24-hour.
 */
@Value
@Builder
public class MaintenanceAdminResponse {
    boolean enabled;
    String titleAz;
    String titleEn;
    String messageAz;
    String messageEn;
    String expectedEndAt;
    String endDate;
    String endTime;
}
