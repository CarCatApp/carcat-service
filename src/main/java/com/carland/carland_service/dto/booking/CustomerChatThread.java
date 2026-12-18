package com.carland.carland_service.dto.booking;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * tr: Müşterinin bir şubeyle sohbet satırı. Her şube ayrı satırdır.
 * en: One branch thread in the customer's chat list. Each branch is its own row.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CustomerChatThread {
    Long branchId;
    String branchName;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    Long conversationId;
    String lastMessageAt;
    String lastMessageFromRole;
    String lastMessageKind;
    String lastMessageText;
    long unreadCount;
}
