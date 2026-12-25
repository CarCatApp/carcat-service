package com.carland.carland_service.dto.request;

import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * tr: Admin push kitle filtresi. phoneNumbers doluysa gender/brand/engine yok sayılır.
 * en: Admin push audience filter. When phoneNumbers is set, gender/brand/engine are ignored.
 */
@Data
public class AdminPushAudienceRequest {
    String gender;
    String brand;
    Long engineTypeId;
    /** Normalized or raw +994… numbers; one entry per phone. */
    List<String> phoneNumbers;
    /**
     * Excel rows. When set, gender/brand/engine/phoneNumbers are ignored.
     * Phone finds the user; other columns fill the template.
     */
    List<Map<String, String>> excelRows;
}
