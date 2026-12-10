package com.carland.carland_service.dto.booking;

import java.time.OffsetDateTime;

/**
 * tr: Şubedeki aktif rezervasyonun sohbet bağlamı için düz satırı.
 * en: Flat row of an active branch booking, used for chat context.
 */
public record ChatActiveBooking(
        Long id,
        String ref,
        String status,
        Long customerUserId,
        String packageName,
        String carBrand,
        String carModel,
        Long carId,
        OffsetDateTime start
) {
}
