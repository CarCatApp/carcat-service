package com.carland.carland_service.dto.booking;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * tr: Partner sohbet kutusundaki bir rezervasyon satırı.
 * en: One booking row in the partner chat dock.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StaffChatThreadView {
    Long bookingId;
    /** Birbaşa konuşma. Rezervasyon satırında boş. */
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    Long conversationId;
    /** true ise mesajlar rezervasyona değil bu konuşmaya yazılır. */
    boolean direct;
    String ref;
    Long branchId;
    String branchName;
    Long customerUserId;
    /** Ad soyad. İkisi de boşsa null; panel telefonu gösterir. */
    String customerName;
    String phone;
    /** Son mesaj, UTC. */
    String lastMessageAt;
    /** customer | branch */
    String lastMessageFromRole;
    /** text | image | file | audio | time_proposal */
    String lastMessageKind;
    /** Önizleme metni; boş olabilir (medya). */
    String lastMessageText;
    long unreadCount;
    /** Aktif rezervasyon yoksa null. */
    StaffChatBookingContext booking;
    /** Gösterilenin dışında, aynı müşterinin bu şubedeki aktif rezervasyon sayısı. */
    int otherActiveBookings;
}
