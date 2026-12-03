package com.carland.carland_service.dto.booking;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.FieldDefaults;

import static lombok.AccessLevel.PRIVATE;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = PRIVATE)
public class ChatConversationView {
    /** Mobile template name; value = booking id string. */
    String reservationId;
    /** open | closed | blocked */
    String state;
    /**
     * tr: Yalnız pending'de true. Confirmed'de saat değişimi kapalı (müşteri kapıda olabilir).
     * en: True only while pending. Time change stays off when confirmed (customer may be at the door).
     */
    Boolean timeChangeAllowed;
    Boolean providerTyping;
}
