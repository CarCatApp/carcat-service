package com.carland.carland_service.dto.response;

import lombok.Builder;
import lombok.Value;

/**
 * tr: app-status içindeki kampanya. Saatler Bakü offset'li ISO-8601.
 * en: Campaign inside app-status. Times are ISO-8601 with the Baku offset.
 */
@Value
@Builder
public class AppIconPublicResponse {
    String key;
    String startsAt;
    String endsAt;
}
