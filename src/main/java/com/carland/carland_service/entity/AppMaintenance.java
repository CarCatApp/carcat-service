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

import java.time.OffsetDateTime;

/**
 * tr: Tek satırlık bakım anahtarı. Uygulama metni ve tahmini bitiş burada durur.
 * en: Singleton maintenance switch. App copy and the expected end live here.
 */
@Entity
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Table(name = "app_maintenance")
public class AppMaintenance {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(nullable = false)
    boolean enabled;

    @Column(name = "title_az", nullable = false, length = 120)
    String titleAz;

    @Column(name = "title_en", nullable = false, length = 120)
    String titleEn;

    @Column(name = "message_az", nullable = false, length = 500)
    String messageAz;

    @Column(name = "message_en", nullable = false, length = 500)
    String messageEn;

    @Column(name = "expected_end_at", columnDefinition = "TIMESTAMP WITH TIME ZONE")
    OffsetDateTime expectedEndAt;

    @Column(name = "updated_at", columnDefinition = "TIMESTAMP WITH TIME ZONE")
    OffsetDateTime updatedAt;
}
