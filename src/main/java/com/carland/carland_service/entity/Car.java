package com.carland.carland_service.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * tr: "cars" tablosunu modelleyen entity; müşteriye ait aracı (VIN, plaka, teknik özellikler, km) ve servis geçmişi ilişkilerini temsil eder.
 * en: Entity modeling the "cars" table; represents a customer's car (VIN, plate, technical specs, mileage) and its service history relations.
 */
@Entity
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Table(name = "cars")
public class Car {

    /** VIN add car. */
    public static final String PATH_VIN = "vin";
    /** Plate check add car. */
    public static final String PATH_PLATE = "plate";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long carId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id")
    @ToString.Exclude
    Customer customer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "business_customer_id")
    @ToString.Exclude
    BusinessCustomer businessCustomer;

    @Column(nullable = false, unique = true)
    private String vin;
    private String plateNumber;
    private String brand;
    private String model;
    private Integer modelYear;
    private Long colorId;

    /**
     * tr: IDDA'nın Azerice renk metni. colorId doluysa boş kalır.
     *     Liste carlist:{owner}:* bu alanı taşır. Add ve edit commit sonrası o listeyi siler.
     * en: IDDA color text in Azerbaijani. Empty when colorId is set.
     *     carlist:{owner}:* carries this field. Add and edit delete that list after commit.
     */
    @Column(name = "idda_color", length = 80)
    private String iddaColor;
    private String engineType;
    private Long engineTypeId;
    private Integer engineVolume;
    private String transmissionType;
    private String bodyType;
    private Long mileage;

    /** Mile counterpart of {@link #mileage}. Filled on every mileage write. */
    @Column(name = "mileage_mile")
    private Long mileageMile;

    /**
     * tr: Add car ve sonraki müşteri yürüyüş yazımında seçilen birim {@code KM|MILE}.
     * en: Unit chosen on add car and later customer mileage writes {@code KM|MILE}.
     */
    @Column(name = "add_car_mileage_unit", length = 8)
    private String addCarMileageUnit;

    /**
     * tr: Kia çekiş tipi {@code FWD|RWD|AWD}. Null = henüz seçilmedi. Bir kez set; geri alma SQL.
     * en: Kia drive type {@code FWD|RWD|AWD}. Null = not chosen yet. Set once; revert via SQL.
     */
    @Column(name = "drive_type", length = 16)
    private String driveType;

    /**
     * tr: Kia transmisyon varyantı {@code AT4|AT6_8|CVT_DCT|MANUAL}. Null = henüz seçilmedi.
     *     VIN'deki {@code transmissionType} (otomatik/manuel metni) ile karıştırma.
     * en: Kia transmission variant {@code AT4|AT6_8|CVT_DCT|MANUAL}. Null = not chosen yet.
     *     Do not confuse with VIN {@code transmissionType} (automatic/manual text).
     */
    @Column(name = "transmission_variant", length = 16)
    private String transmissionVariant;

    /**
     * tr: {@code BELT|CHAIN}. Null = henüz sorulmadı. Zincir → timing belt percentage DEACTIVATED.
     * en: {@code BELT|CHAIN}. Null = not asked yet. Chain → timing belt percentage DEACTIVATED.
     */
    @Column(name = "timing_belt_choice", length = 16)
    private String timingBeltChoice;

    /**
     * tr: Marka metni Kia içeriyorsa true. Add, edit, IDDA ve Hyper markayı yazınca birlikte set edilir.
     * en: True when the brand text contains Kia. Set together with the brand on add, edit, IDDA and Hyper.
     */
    @Column(name = "is_kia", nullable = false)
    @ColumnDefault("false")
    @Builder.Default
    private Boolean isKia = false;

    /**
     * tr: Marka metni Hyundai içeriyorsa true. Add, edit, IDDA ve Hyper markayı yazınca birlikte set edilir.
     * en: True when the brand text contains Hyundai. Set together with the brand on add, edit, IDDA and Hyper.
     */
    @Column(name = "is_hyundai", nullable = false)
    @ColumnDefault("false")
    @Builder.Default
    private Boolean isHyundai = false;

    /**
     * tr: Müştərinin özü km yazdığı Bakı vaxtı. Staff, Hyper və booking bu sahəni dəyişmir.
     *     carlist JSON-una girmir.
     * en: Baku time when the customer themselves wrote the mileage. Staff, Hyper and booking do not change it.
     *     It is not part of the carlist JSON.
     */
    @Column(name = "last_mileage_update_at")
    private LocalDateTime lastMileageUpdateAt;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private BigDecimal allTimeCost;
    /** Successful AI photo generates (informational). */
    Integer aiPhotoGenerateCount;
    /** Last time an AI generate job was started for this car. */
    LocalDateTime aiPhotoLastGenerateAt;
    /** OTP-style unlock instant. Generate and prompt-field edit are locked until this time. */
    LocalDateTime aiPhotoGenerateLockedUntil;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "template_id")
    @ToString.Exclude
    private MaintenanceTemplate maintenanceTemplate;

    @OneToMany(mappedBy = "car")
    @Builder.Default
    @JsonIgnore
    @ToString.Exclude
    List<ServiceHistory> serviceHistoryList = new ArrayList<>();

    @OneToMany(mappedBy = "car")
    @Builder.Default
    @JsonIgnore
    @ToString.Exclude
    List<CustomerServiceRecord> serviceRecordList = new ArrayList<>();
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "vin_provided_fields")
    private List<String> vinProvidedFields;

    /** tr: Araç bir IDDA plaka kaydından yazıldı. / en: The car was written from an IDDA plate check. */
    Boolean fromIdda;

    /**
     * tr: Müşterinin değiştiremeyeceği IDDA alanları. Sonraki yazımı yalnız yeni bir IDDA add yapar.
     * en: IDDA fields the customer cannot change. Only a later IDDA add writes them again.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "idda_provided_fields")
    private List<String> iddaProvidedFields;

    /**
     * tr: Son ekleme yolu. {@code vin} = VIN add, {@code plate} = plate check.
     *     Kolon varsayılanı vin. Eski satırda idda_provided_fields doluysa plate.
     *     Bundan sonra yazan akış (VIN add veya plate check) bu alanı kendi değeriyle ezer.
     * en: Last add path. {@code vin} = VIN add, {@code plate} = plate check.
     *     Column default is vin. An older row with idda_provided_fields set is plate.
     *     From now on the writing flow (VIN add or plate check) overwrites this with its own value.
     */
    @Column(name = "path", nullable = false, length = 16)
    @ColumnDefault("'vin'")
    @Builder.Default
    private String path = PATH_VIN;

    /** Partner ids ({@code partners.id}) where this car received service. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "serviced_partner_ids")
    @Builder.Default
    private List<String> servicedPartnerIds = new ArrayList<>();

    /**
     * Branch ids for the car-list badges.
     * Mobile: {@code GET /api/v1/photo/for/branch/badge-logo/get/{branchId}}.
     * Null means not filled yet. Empty means filled and there is no branch badge.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "serviced_branch_ids")
    private List<String> servicedBranchIds;

    @PrePersist
    @PreUpdate
    void ensureVinProvidedFields() {
        if (vinProvidedFields == null) {
            vinProvidedFields = Collections.emptyList();
        }
        if (servicedPartnerIds == null) {
            servicedPartnerIds = new ArrayList<>();
        }
        if (path == null || path.isBlank()) {
            path = PATH_VIN;
        }
    }

}

