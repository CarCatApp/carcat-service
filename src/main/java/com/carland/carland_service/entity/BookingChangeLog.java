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
 * tr: Rezervasyon sahə dəyişikliyi. Status, xidmət, qiymət, saat, səbəb.
 * en: One booking field change. Status, services, price, hour, reason.
 */
@Entity
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Table(
        name = "booking_change_log",
        indexes = @Index(name = "idx_booking_change_log_booking", columnList = "booking_id, changed_at")
)
public class BookingChangeLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(name = "booking_id", nullable = false)
    Long bookingId;

    @Column(nullable = false, length = 32)
    String field;

    @Column(name = "old_value", length = 1000)
    String oldValue;

    @Column(name = "new_value", length = 1000)
    String newValue;

    @Column(name = "changed_at", nullable = false, columnDefinition = "TIMESTAMP WITH TIME ZONE")
    OffsetDateTime changedAt;

    @Column(name = "changed_by_id")
    Long changedById;

    @Column(name = "changed_by_role", nullable = false, length = 16)
    String changedByRole;

    @PrePersist
    void onCreate() {
        if (changedAt == null) {
            changedAt = OffsetDateTime.now();
        }
    }
}
