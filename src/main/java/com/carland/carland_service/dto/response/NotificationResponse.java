package com.carland.carland_service.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * tr: Bildirim listesi öğesi. Deep-link field'leri (v, screen, …) null ise JSON'da yok (köhnə entry).
 * en: Notification list item. Deep-link fields omitted when null (legacy entries).
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class NotificationResponse {
    Long id;
    String type;
    String title;
    String notificationText;

    /** Contract version — wire name {@code v}. */
    @JsonProperty("v")
    String v;

    String screen;
    String carId;
    String itemCode;
    String branchId;
    String bookingId;
    String serviceId;
}
