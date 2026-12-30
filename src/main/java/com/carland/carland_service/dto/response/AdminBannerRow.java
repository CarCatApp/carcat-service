package com.carland.carland_service.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;

@Data
@Builder
public class AdminBannerRow {
    Long id;
    String type;
    String lang;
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
    LocalDate expireDate;
    Long branchId;
    String url;
    Integer sortOrder;
    @JsonProperty("%")
    Integer percent;
    Boolean showing;
    String status;
}
