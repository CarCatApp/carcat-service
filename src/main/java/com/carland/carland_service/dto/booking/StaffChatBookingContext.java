package com.carland.carland_service.dto.booking;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * tr: Sohbet satırında gösterilen aktif rezervasyon. Aktif rezervasyon yoksa thread'de null durur.
 * en: The active booking shown on a chat row. Null on the thread when none is active.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StaffChatBookingContext {
    Long bookingId;
    String bookingNumber;
    List<String> services;
    /** ISO-8601, offset dahil. Örnek 2026-12-31T10:00:00+04:00. */
    String slotStart;
    String status;
    /** Marka model · plaka. Parça yoksa boş kalır. */
    String vehicle;
}
