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
 * tr: Admin panel yardımcı hesabı. customers / auth users satırı değildir.
 * en: Admin-panel helper account. Not a customers or auth users row.
 */
@Entity
@Table(name = "panel_helper")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class PanelHelper {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(name = "phone_number", nullable = false, unique = true, length = 20)
    String phoneNumber;

    @Column(name = "pin_hash", nullable = false, length = 255)
    String pinHash;

    @Column(name = "helper_role", nullable = false, length = 32)
    String role;

    @Column(name = "account_status", nullable = false, length = 32)
    String status;

    @Column(length = 80)
    String name;

    @Column(name = "created_at", nullable = false)
    LocalDateTime createdAt;
}
