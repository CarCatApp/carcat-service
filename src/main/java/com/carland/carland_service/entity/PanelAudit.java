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
 * tr: Admin panel işlem defteri. Şifre ve OTP yazılmaz.
 * en: Admin-panel action ledger. Passwords and OTP codes are not stored.
 */
@Entity
@Table(name = "panel_audit")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class PanelAudit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(name = "created_at", nullable = false)
    LocalDateTime createdAt;

    @Column(nullable = false, length = 160)
    String actor;

    @Column(nullable = false, length = 80)
    String action;

    @Column(name = "section_key", nullable = false, length = 64)
    String sectionKey;

    @Column(length = 200)
    String target;

    @Column(name = "old_value", length = 500)
    String oldValue;

    @Column(name = "new_value", length = 500)
    String newValue;
}
