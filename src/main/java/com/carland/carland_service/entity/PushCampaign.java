package com.carland.carland_service.entity;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;

/**
 * tr: Admin toplu push kampanyası; kuyrukta durur, arka planda FCM multicast ile işlenir.
 * en: Admin bulk push campaign; queued then processed in the background via FCM multicast.
 */
@Entity
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Table(name = "push_campaigns")
public class PushCampaign {

    public static final String SCHEDULED = "SCHEDULED";
    public static final String QUEUED = "QUEUED";
    public static final String SENDING = "SENDING";
    public static final String COMPLETED = "COMPLETED";
    public static final String FAILED = "FAILED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    /** az title (required). */
    @Column(nullable = false, length = 100)
    String title;

    /** az body. Empty with Excel rows means join the other columns in order. */
    @Column(nullable = false, length = 300)
    String body;

    @Column(name = "title_en", length = 100)
    String titleEn;

    @Column(name = "body_en", length = 300)
    String bodyEn;

    @Column(name = "title_ru", length = 100)
    String titleRu;

    @Column(name = "body_ru", length = 300)
    String bodyRu;

    /** USER or GUEST. Null = USER. */
    @Column(name = "filter_account_type", length = 16)
    String filterAccountType;

    @Column(name = "filter_gender", length = 16)
    String filterGender;

    @Column(name = "filter_brand", length = 64)
    String filterBrand;

    @Column(name = "filter_engine_type_id")
    Long filterEngineTypeId;

    @Column(name = "filter_engine_type_name", length = 64)
    String filterEngineTypeName;

    /**
     * tr: Satır satır +994… numaralar. Doluysa diğer filtreler yok sayılır.
     *     Kolon text; karakter sınırı yok. Adet sınırı 10_000, servistedir.
     * en: One +994… number per line. When set, the other filters are ignored.
     *     Column is text; no character cap. The 10_000 count cap is in the service.
     */
    @Column(name = "filter_phones", columnDefinition = "text")
    String filterPhones;

    /**
     * tr: Yüklenen Excel satırları JSON. Doluysa metin bu hücrelerden dolar, DB ad/marka kullanılmaz.
     * en: Uploaded Excel rows as JSON. When set, copy is filled from these cells, not DB name/brand.
     */
    @Column(name = "excel_rows", columnDefinition = "text")
    String excelRows;

    @Column(name = "payload_v", length = 8)
    String payloadV;

    @Column(name = "payload_screen", length = 64)
    String payloadScreen;

    @Column(name = "payload_type", length = 64)
    String payloadType;

    @Column(name = "payload_link", length = 500)
    String payloadLink;

    @Column(name = "promo_code", length = 64)
    String promoCode;

    @Column(name = "promo_id")
    Long promoId;

    @Column(nullable = false, length = 16)
    String status;

    @Column(name = "audience_count", nullable = false)
    @Builder.Default
    Integer audienceCount = 0;

    @Column(name = "success_count", nullable = false)
    @Builder.Default
    Integer successCount = 0;

    @Column(name = "failed_count", nullable = false)
    @Builder.Default
    Integer failedCount = 0;

    @Column(name = "created_by", length = 64)
    String createdBy;

    @Column(name = "error_message", length = 512)
    String errorMessage;

    @Column(name = "created_at", nullable = false)
    LocalDateTime createdAt;

    /** Asia/Baku wall time. Null = send as soon as queued. */
    @Column(name = "scheduled_at")
    LocalDateTime scheduledAt;

    @Column(name = "started_at")
    LocalDateTime startedAt;

    @Column(name = "finished_at")
    LocalDateTime finishedAt;
}
