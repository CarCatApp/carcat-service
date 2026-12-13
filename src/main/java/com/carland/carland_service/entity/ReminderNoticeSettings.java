package com.carland.carland_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.AccessLevel;

/**
 * tr: Xatırlatma mətnləri və aç-bağla. Tək sətir, id = 1. Göndərmə yoxdur.
 * en: Reminder copy and switches. One row, id = 1. Nothing is sent from here.
 */
@Entity
@Table(name = "reminder_notice_settings")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ReminderNoticeSettings {

    public static final long ROW_ID = 1L;

    @Id
    Long id;

    @Column(name = "soon_enabled", nullable = false)
    boolean soonEnabled;

    @Column(name = "due_enabled", nullable = false)
    boolean dueEnabled;

    @Column(name = "mileage_enabled", nullable = false)
    boolean mileageEnabled;

    @Column(name = "soon_percent", nullable = false)
    int soonPercent;

    @Column(name = "due_percent", nullable = false)
    int duePercent;

    @Column(name = "mileage_interval_days", nullable = false)
    int mileageIntervalDays;

    @Column(name = "soon_title_az", nullable = false, length = 120)
    String soonTitleAz;
    @Column(name = "soon_title_en", nullable = false, length = 120)
    String soonTitleEn;
    @Column(name = "soon_title_ru", nullable = false, length = 120)
    String soonTitleRu;
    @Column(name = "soon_body_az", nullable = false, length = 500)
    String soonBodyAz;
    @Column(name = "soon_body_en", nullable = false, length = 500)
    String soonBodyEn;
    @Column(name = "soon_body_ru", nullable = false, length = 500)
    String soonBodyRu;

    @Column(name = "due_title_az", nullable = false, length = 120)
    String dueTitleAz;
    @Column(name = "due_title_en", nullable = false, length = 120)
    String dueTitleEn;
    @Column(name = "due_title_ru", nullable = false, length = 120)
    String dueTitleRu;
    @Column(name = "due_body_az", nullable = false, length = 500)
    String dueBodyAz;
    @Column(name = "due_body_en", nullable = false, length = 500)
    String dueBodyEn;
    @Column(name = "due_body_ru", nullable = false, length = 500)
    String dueBodyRu;

    @Column(name = "mileage_title_az", nullable = false, length = 120)
    String mileageTitleAz;
    @Column(name = "mileage_title_en", nullable = false, length = 120)
    String mileageTitleEn;
    @Column(name = "mileage_title_ru", nullable = false, length = 120)
    String mileageTitleRu;
    @Column(name = "mileage_body_az", nullable = false, length = 500)
    String mileageBodyAz;
    @Column(name = "mileage_body_en", nullable = false, length = 500)
    String mileageBodyEn;
    @Column(name = "mileage_body_ru", nullable = false, length = 500)
    String mileageBodyRu;
}
