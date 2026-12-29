package com.carland.carland_service.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * tr: Kasko sorğusunun nəticəsi. Mobil uğur və ya xəta mesajını buradan göstərir.
 * en: Outcome of a casco request. The app shows the success or error text from here.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CascoRequestResponse {
    private Long id;
    private Long carId;
    private String status;
    private String message;
}
