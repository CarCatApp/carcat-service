package com.carland.carland_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

/**
 * tr: Admin panel şifre sıfırlama kodu. Düz kod yazılmaz.
 * en: Admin-panel password-reset code. The plain code is not stored.
 */
@Entity
@Table(name = "panel_account_otp")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class PanelAccountOtp {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(nullable = false, length = 160)
    String email;

    @Column(name = "code_hash", nullable = false, length = 255)
    String codeHash;

    @Column(nullable = false, length = 32)
    String status;

    @Column(name = "verify_fail_count", nullable = false)
    int verifyFailCount;

    @Column(name = "created_at", nullable = false)
    LocalDateTime createdAt;
}
