package com.carland.carland_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

/**
 * tr: Kasko yenileme sorğusu. Müştəri carId göndərir; ad, avtomobil və tarixçə mailə yazılır.
 *     Status: PENDING (yazıldı), SENT (ən azı bir ünvana getdi), MAIL_FAILED (heç birinə getmədi).
 * en: Casco renewal request. The customer sends carId; name, car and history go in the letter.
 *     Status: PENDING (saved), SENT (at least one address accepted), MAIL_FAILED (none accepted).
 */
@Entity
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Table(name = "casco_requests")
public class CascoRequest {

    public static final String PENDING = "PENDING";
    public static final String SENT = "SENT";
    public static final String MAIL_FAILED = "MAIL_FAILED";
    public static final String TYPE_RENEWAL = "CASCO_RENEWAL";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(name = "customer_user_id", nullable = false)
    Long customerUserId;

    @Column(name = "car_id", nullable = false)
    Long carId;

    @Column(name = "request_type", nullable = false, length = 32)
    String requestType;

    @Column(nullable = false, length = 16)
    String status;

    @Column(name = "customer_name", length = 120)
    String customerName;

    @Column(name = "customer_surname", length = 120)
    String customerSurname;

    @Column(name = "customer_phone", length = 40)
    String customerPhone;

    @Column(name = "customer_mail", length = 180)
    String customerMail;

    @Column(length = 32)
    String vin;

    @Column(name = "plate_number", length = 32)
    String plateNumber;

    @Column(length = 80)
    String brand;

    @Column(length = 80)
    String model;

    @Column(name = "mail_error", length = 240)
    String mailError;

    @Column(name = "created_at", nullable = false)
    LocalDateTime createdAt;

    @Column(name = "mailed_at")
    LocalDateTime mailedAt;

    @PrePersist
    void stamp() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
        if (requestType == null || requestType.isBlank()) {
            requestType = TYPE_RENEWAL;
        }
        if (status == null || status.isBlank()) {
            status = PENDING;
        }
    }
}
