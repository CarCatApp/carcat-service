package com.carland.carland_service.dto.booking;

import com.fasterxml.jackson.annotation.JsonInclude;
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
    /** Mobile template name; value = booking id string. Empty on a direct thread. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    String reservationId;
    /** Direct thread id. Empty on a booking thread. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    String conversationId;
    /** Direct thread branch. Empty on a booking thread. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    String branchId;
    /** open | closed | blocked */
    String state;
    /**
     * tr: Yalnız pending'de true. Confirmed'de saat değişimi kapalı (müşteri kapıda olabilir).
     * en: True only while pending. Time change stays off when confirmed (customer may be at the door).
     */
    Boolean timeChangeAllowed;
    Boolean providerTyping;
}
