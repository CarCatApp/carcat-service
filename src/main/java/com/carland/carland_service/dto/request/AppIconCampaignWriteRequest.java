package com.carland.carland_service.dto.request;

import lombok.Data;

/**
 * tr: Admin kampanya kaydı. Panel gün + 24 saat yollar. API startsAt/endsAt ISO da yollayabilir.
 * en: Admin campaign save. The panel sends date + 24-hour time. An API client may send ISO startsAt/endsAt.
 */
@Data
public class AppIconCampaignWriteRequest {

    String iconKey;
    Boolean enabled;
    String startDate;
    String startTime;
    String endDate;
    String endTime;
    String startsAt;
    String endsAt;
}
