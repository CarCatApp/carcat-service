package com.carland.carland_service.dto.response;

import lombok.Builder;
import lombok.Value;

/**
 * tr: Admin kampanya satırı. Panel gün ve 24 saat alanlarını da okur.
 * en: Admin campaign row. The panel also reads the date and 24-hour fields.
 */
@Value
@Builder
public class AppIconCampaignAdminResponse {
    Long id;
    String iconKey;
    boolean enabled;
    String startsAt;
    String endsAt;
    String startDate;
    String startTime;
    String endDate;
    String endTime;
}
