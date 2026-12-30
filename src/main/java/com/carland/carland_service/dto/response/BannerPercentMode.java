package com.carland.carland_service.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * tr: Mobil banner listesinin faiz durumu. all, with veya without.
 * en: Percent mode for the mobile banner list. all, with, or without.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BannerPercentMode {
    private String mode;
}
