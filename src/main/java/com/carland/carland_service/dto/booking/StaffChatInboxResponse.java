package com.carland.carland_service.dto.booking;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * tr: Şubenin sohbet listesi. Okunmamışlar üstte, her grup son mesaja göre yeniden eskiye.
 * en: Branch chat list. Unread first, each group newest message first.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StaffChatInboxResponse {
    List<StaffChatThreadView> threads;
    /** Aynı şubenin rezervasyonsuz konuşmaları. */
    List<StaffChatThreadView> directThreads;
    /** Head için şube seçici. Diğer rollerde boş veya null. */
    List<StaffChatBranchOption> branches;
}
