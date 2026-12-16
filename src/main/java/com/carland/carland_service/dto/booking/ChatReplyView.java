package com.carland.carland_service.dto.booking;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.FieldDefaults;

import static lombok.AccessLevel.PRIVATE;

/**
 * tr: Cavabın üstündəki qısa sitat. Mətn 140 simvoldan uzunsa kəsilir.
 * en: Short quote above a reply. Text longer than 140 characters is cut.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = PRIVATE)
public class ChatReplyView {
    String serverId;
    String fromRole;
    String kind;
    String text;
    String fileName;
}
