package com.carland.carland_service.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * tr: Bir aracın partner serviste geçirdiği tek bir servis ziyaretini (visits tablosu) temsil eden JPA entity'sidir;
 *     ziyaretin tarihi, kilometresi, maliyeti, servis merkezi ve satır/parça detaylarını tutar.
 * en: JPA entity representing a single service visit of a car at a partner service center (visits table);
 *     holds visit date, mileage, costs, service center info and line/part details.
 */
@Entity
@Table(name = "visits", uniqueConstraints = {
        @UniqueConstraint(name = "uk_visits_car_hyper_record", columnNames = {"car_id", "hyper_record_id"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = {"car", "services", "parts"})
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Visit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @EqualsAndHashCode.Include
    private Long id;

    /** Hyper record id. Null for visits written by the partner panel ({@link #source} = panel). */
    @Column(name = "hyper_record_id")
    private Long hyperRecordId;

    /**
     * tr: Kaydın kaynağı. null/hyper = Hyper GET veya webhook, "panel" = partner panelində "Xidməti tamamla".
     * en: Where the row came from. null/hyper = Hyper GET or webhook, "panel" = partner panel "Complete service".
     */
    @Column(name = "source", length = 16)
    private String source;

    /**
     * tr: Webhook POST-un gətirdiyi nömrə. Köhnə sətirdə boşdur, o zaman arabanın nömrəsi işlənir.
     * en: Plate on the webhook POST. Blank on older rows, which then use the car's plate.
     */
    @Column(name = "webhook_plate", length = 40)
    private String webhookPlate;

    /** Panel visits: the completed booking. */
    @Column(name = "booking_id")
    private Long bookingId;

    @Column(name = "branch_id")
    private Long branchId;

    /** Panel visits: package snapshot (name + price in AZN) at completion time. */
    @Column(name = "package_name", length = 80)
    private String packageName;

    @Column(name = "package_price", precision = 12, scale = 2)
    private BigDecimal packagePrice;

    /** Panel visits: overall discount % applied after line discounts. */
    @Column(name = "discount_percent", precision = 5, scale = 2)
    private BigDecimal discountPercent;

    /** Panel visits: customer's repair / inspection text from the booking. */
    @Column(name = "inspection_note", length = 1000)
    private String inspectionNote;

    /** Panel visits: one operator note for the whole visit (not per line). */
    @Column(name = "notes", length = 1000)
    private String notes;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "car_id", nullable = false)
    private Car car;

    private String serviceType;

    private LocalDate lastServiceDate;

    private Integer lastServiceMileage;

    @Column(name = "last_service_mileage_mile")
    private Integer lastServiceMileageMile;

    private String invoiceNumber;

    private String dealer;

    /** {@link com.carland.carland_service.enums.PartnerId} — references {@code partners.id}. */
    private Long serviceCenterId;

    /** Denormalized partner display name at write time. */
    private String serviceCenterName;

    @Column(precision = 12, scale = 2)
    private BigDecimal costAmount;

    private String costCurrency;

    @Column(precision = 12, scale = 2)
    private BigDecimal finalCostAmount;

    private String finalCostCurrency;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "service_groups", columnDefinition = "jsonb")
    private List<String> serviceGroups;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    /**
     * tr: Webhook CREATE/PUT olayları (append-only JSON dizi). Müşteri API'sinde dönülmez.
     * en: Webhook CREATE/PUT events (append-only JSON array). Not returned on the customer API.
     */
    @Builder.Default
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "edit_history", columnDefinition = "jsonb")
    private List<Map<String, Object>> editHistory = new ArrayList<>();

    @Builder.Default
    @OneToMany(mappedBy = "visit", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private List<VisitServiceLine> services = new ArrayList<>();

    @Builder.Default
    @BatchSize(size = 32)
    @OneToMany(mappedBy = "visit", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private List<VisitPart> parts = new ArrayList<>();

    /**
     * tr: Ziyarete bir servis satırı ekler ve çift yönlü ilişkiyi (line → visit) kurar.
     * en: Adds a service line to this visit and wires the bidirectional relation (line → visit).
     */
    /**
     * tr: Yeni satırda createdAt boşsa yazılır. Karkat'a giriş sırası bu saate bakılır.
     * en: A new row with an empty createdAt gets one. Karkat arrival order uses this clock.
     */
    @PrePersist
    void stampCreatedAt() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    public void addService(VisitServiceLine service) {
        services.add(service);
        service.setVisit(this);
    }

    /**
     * tr: Ziyarete bir parça kaydı ekler ve çift yönlü ilişkiyi (part → visit) kurar.
     * en: Adds a part record to this visit and wires the bidirectional relation (part → visit).
     */
    public void addPart(VisitPart part) {
        parts.add(part);
        part.setVisit(this);
    }
}
