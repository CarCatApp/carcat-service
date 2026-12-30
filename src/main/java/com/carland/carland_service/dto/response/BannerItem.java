package com.carland.carland_service.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * tr: Mobil banner öğesi. title, description, context ve lang Accept-Language ile seçilen dildir. id üç dilde aynıdır.
 *     % doluysa Accept-Language metnidir: az "15% endirim", en "15% off", ru "скидка 15%". null ise mobil gizler.
 * en: Mobile banner item. title, description, context and lang are the Accept-Language copy. id is the same for all three.
 *     A filled % is the Accept-Language label: az "15% endirim", en "15% off", ru "скидка 15%". Mobile hides a null value.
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
    @JsonProperty("%")
    private String percent;
    private boolean showing;
    private String status;
}
