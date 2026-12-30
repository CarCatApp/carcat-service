package com.carland.carland_service.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.time.LocalDate;

@Data
public class AdminBannerSaveRequest {
    String title;
    String description;
    String context;
    String titleEn;
    String descriptionEn;
    String contextEn;
    String titleRu;
    String descriptionRu;
    String contextRu;
    Long promoId;
    String type;
    String lang;
    LocalDate expireDate;
    Long branchId;
    String url;
    Integer sortOrder;
    /** tr: JSON adı %. Yalnız rakam, örn. "15". Boşsa null. / en: JSON name is %. Digits only, e.g. "15". Blank stays null. */
    @JsonProperty("%")
    String percent;
    Boolean showing;
    String status;
}
