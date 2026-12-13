package com.carland.carland_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

/**
 * tr: Bir araba və parça üçün göndərilmiş və ya bilərəkdən atlanmış xatırlatma.
 *     Eyni dövrə ikinci dəfə getmir. Yeni servis yeni dövrədir.
 * en: A reminder already sent or deliberately skipped for one car and part.
 *     The same cycle does not send twice. A new service starts a new cycle.
 */
@Entity
@Table(name = "reminder_notice_sends", uniqueConstraints = @UniqueConstraint(
        name = "uk_reminder_notice_send",
        columnNames = {"car_id", "percentage_id", "kind", "cycle_key"}
))
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ReminderNoticeSend {

    public static final String KIND_SOON = "SOON";
    public static final String KIND_DUE = "DUE";
    public static final String KIND_MILEAGE = "MILEAGE";

    public static final String STATUS_SENT = "SENT";
    public static final String STATUS_SKIPPED = "SKIPPED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(name = "car_id", nullable = false)
    Long carId;

    /** Mileage reminders use 0. Maintenance reminders use the percentage row id. */
    @Column(name = "percentage_id", nullable = false)
    Long percentageId;

    @Column(nullable = false, length = 16)
    String kind;

    @Column(name = "cycle_key", nullable = false, length = 80)
    String cycleKey;

    @Column(nullable = false, length = 16)
    String status;

    @Column(name = "created_at", nullable = false)
    LocalDateTime createdAt;
}
