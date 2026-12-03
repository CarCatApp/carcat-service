package com.carland.carland_service.dto.response;

import lombok.Builder;
import lombok.Value;

/**
 * tr: Uygulama açılışında, PIN'den önce okunan bakım durumu.
 * en: Maintenance status the app reads on launch, before the PIN screen.
 */
@Value
@Builder
public class AppStatusResponse {
    boolean maintenance;
    String title;
    String message;
    String expectedEndAt;
}
