package com.carland.carland_service.dto.booking;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * tr: "Xidməti tamamla" pəncərəsinin başlanğıc məlumatı. Pullar AZN (qəpik deyil).
 * en: Initial data for the "Complete service" dialog. Money is AZN (not qəpik).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StaffCompletionDraftView {
    Long bookingId;
    String ref;
    /** detailed | webhook. Webhook branches complete without the form. */
    String completionMode;
    /**
     * tr: Növbənin təyin olunduğu gün. Ziyarət tarixi bununla açılır və bundan əvvəl seçilmir.
     * en: The day the booking is scheduled for. The visit date opens on this day and cannot be earlier.
     */
    LocalDate appointmentDay;
    /** Car mileage on file. The arrival field starts empty; the operator types it. */
    Long carMileage;
    Long carMileageMile;
    /** Package currently stored on the booking. Null when the booking has none. */
    Long carePackageId;
    String packageName;
    BigDecimal packagePrice;
    /** Package lines with periodic=false: written as info lines, no card. */
    List<String> packageInfoLines;
    /** Customer's təmir/yoxlanış text, if any. */
    String inspectionNote;
    /** Cards the dialog opens with: periodic package lines, booked individual services, inspection. */
    List<StaffCompletionCardView> cards;
    /** "Yeni xidmət → Dövri": individual services this branch has enabled. */
    List<StaffCompletionCardView> individualCatalog;
    /** "Yeni xidmət → Paket": active packages of this branch. One package at a time. */
    List<StaffCompletionPackageOption> packageCatalog;
    /** Brand/models by heading (Settings → Xidmətlərə uyğun marka və model), with unit prices. */
    List<BookingBrandModelGroupView> goods;
}
