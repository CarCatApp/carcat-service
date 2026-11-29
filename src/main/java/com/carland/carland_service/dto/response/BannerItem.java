package com.carland.carland_service.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * tr: Mobil banner öğesi. title, description, context ve lang Accept-Language ile seçilen dildir. id üç dilde aynıdır.
 * en: Mobile banner item. title, description, context and lang are the Accept-Language copy. id is the same for all three.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BannerItem {
    private Long id;
    private String type;
    private String lang;
    private String title;
    private String description;
    private String context;
    private Long promoId;
    private LocalDate expireDate;
    private Long branchId;
    private String url;
    private Integer sortOrder;
    private boolean showing;
    private String status;
}
