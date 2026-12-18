package com.carland.carland_service.dto.booking;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * tr: Partner rəy siyahısı. Səhifə 1-dən başlayır, 20 sətir, ən yeni əvvəl.
 * en: Partner feedback list. Page starts at 1, 20 rows, newest first.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StaffBookingFeedbackPage {
    List<StaffBookingFeedbackListRow> items;
    int page;
    int pageSize;
    long total;
    int totalPages;
}
