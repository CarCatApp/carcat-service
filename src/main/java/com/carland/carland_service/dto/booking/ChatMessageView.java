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
public class ChatMessageView {
    String clientMessageId;
    String serverId;
    String authorId;
    /** customer | branch | system — partner-ui uses this; mobile may ignore. */
    String fromRole;
    String createdAt;
    String kind;
    String text;
    /** Empty when this message is not a reply. Same value as {@code replyTo.serverId}. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    String repliedMessageId;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    ChatReplyView replyTo;
    String delivery;
    Boolean rebook;
    Object attachment;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    ChatTimeProposalView proposal;
}
