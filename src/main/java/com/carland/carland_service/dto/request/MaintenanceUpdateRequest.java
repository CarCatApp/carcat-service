package com.carland.carland_service.dto.request;

import lombok.Data;

/**
 * tr: Admin bakım kaydı. Panel gün + saat yollar. API istemcisi expectedEndAt de yollayabilir.
 * en: Admin maintenance save. The panel sends date + time. An API client may send expectedEndAt.
 */
@Data
public class MaintenanceUpdateRequest {

    Boolean enabled;
    String titleAz;
    String titleEn;
    String messageAz;
    String messageEn;
    String endDate;
    String endTime;
    String expectedEndAt;
}
