package com.carland.carland_service.dto.request;

import lombok.Data;

/**
 * tr: Müştəri yalnız seçdiyi avtomobilin id-sini göndərir. Qalanını backend doldurur.
 * en: The customer sends only the chosen car id. The backend fills the rest.
 */
@Data
public class CascoRequestBody {
    private Long carId;
}
