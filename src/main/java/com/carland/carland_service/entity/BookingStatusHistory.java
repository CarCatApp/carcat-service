package com.carland.carland_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.FieldDefaults;

import java.time.OffsetDateTime;

/**
 * tr: Rezervasyon statusunun hər keçidi. Sətir yenilənmir.
 * en: One booking status transition. Rows are not updated.
 */
@Entity
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Table(
        name = "booking_status_history",
        indexes = @Index(name = "idx_booking_status_history_booking", columnList = "booking_id, changed_at")
)
public class BookingStatusHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(name = "booking_id", nullable = false)
    Long bookingId;

    @Column(name = "from_status", length = 16)
    String fromStatus;

    @Column(name = "to_status", nullable = false, length = 16)
    String toStatus;

    @Column(name = "changed_at", nullable = false, columnDefinition = "TIMESTAMP WITH TIME ZONE")
    OffsetDateTime changedAt;

    @Column(name = "changed_by_id")
    Long changedById;

    /** service, customer, admin, system */
    @Column(name = "changed_by_role", nullable = false, length = 16)
    String changedByRole;

    @Column(length = 500)
    String reason;

    @PrePersist
    void onCreate() {
        if (changedAt == null) {
            changedAt = OffsetDateTime.now();
        }
    }
}
