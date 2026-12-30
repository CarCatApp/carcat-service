package com.carland.carland_service.dto.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * tr: Login öncesi FCM token kaydı. userId yok. previousDeviceToken FCM yenilenince eski token'dır.
 * en: Pre-login FCM token registration. No userId. previousDeviceToken is the old token after an FCM refresh.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GuestDeviceTokenRequest {
    private String deviceToken;
    private String platform;
    private String language;
    private String previousDeviceToken;
}
