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
 * tr: Admin panel girişi. Müşteri users satırı değildir. E-posta küçük harfle durur.
 * en: Admin-panel login. Not a customer users row. Email is stored in lower case.
 */
@Entity
@Table(name = "panel_account")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class PanelAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(nullable = false, unique = true, length = 160)
    String email;

    @Column(name = "password_hash", nullable = false, length = 255)
    String passwordHash;

    @Column(name = "account_role", nullable = false, length = 32)
    String role;

    @Column(name = "account_status", nullable = false, length = 32)
    String status;

    @Column(name = "display_name", length = 80)
    String name;

    @Column(name = "created_at", nullable = false)
    LocalDateTime createdAt;
}
