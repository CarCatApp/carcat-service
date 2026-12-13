package com.carland.carland_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.AccessLevel;

import java.time.LocalDateTime;

/**
 * tr: Ayar dəyişikliyi. Kim, Bakı vaxtı, köhnə, yeni. 24 saat.
 * en: A settings change. Who, Baku time, old value, new value. 24-hour.
 */
@Entity
@Table(name = "reminder_notice_audits")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ReminderNoticeAudit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(nullable = false, length = 40)
    String actor;

    @Column(name = "changed_at", nullable = false)
    LocalDateTime changedAt;

    @Column(name = "field_label", nullable = false, length = 80)
    String fieldLabel;

    @Column(name = "old_value", nullable = false, length = 500)
    String oldValue;

    @Column(name = "new_value", nullable = false, length = 500)
    String newValue;
}
