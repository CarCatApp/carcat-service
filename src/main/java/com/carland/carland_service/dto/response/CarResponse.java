package com.carland.carland_service.dto.response;


import com.carland.carland_service.util.PlateNumberSerializer;
import com.carland.carland_service.util.PlateNumbers;
import com.fasterxml.jackson.annotation.JsonAnyGetter;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * tr: CarController araç sorgularında dönen yanıt DTO'su. Aracın kimlik, teknik özellik, kilometre ve toplam masraf bilgilerini içerir.
 * en: Response DTO returned by CarController car queries. Contains the car's identity, technical specs, mileage and all-time cost info.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CarResponse {
    private Long carId;
    private Long customerId;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Long businessCustomerId;
    private String vin;
    @JsonSerialize(using = PlateNumberSerializer.class)
    private String plateNumber;
    private String brand;
    private String model;
    private Integer modelYear;
    private String color;
    private String engineType;
    private Integer engineVolume;
    private String transmissionType;
    private Long mileage;
    private Long mileageMile;
    /** {@code KM} or {@code MILE}. Last customer mileage write. */
    private String addCarMileageUnit;
    /** New carlist JSON sets this. Old cache without it is dropped. */
    private Boolean distanceUnits;
    private LocalDateTime updatedAt;
    private LocalDateTime createdAt;
    private String bodyType;
    private String message;
    private List<String> vinProvidedFields;
    private List<String> iddaProvidedFields;
    private Boolean fromIdda;
    private Boolean engineTypeLocked;
    private Long colorId;
    /** tr: IDDA'nın Azerice renk metni. Araçta saklanır. colorId doluysa null. / en: IDDA color text in Azerbaijani, stored on the car. Null when colorId is set. */
    private String iddaColor;
    private Integer iddaStatusCode;
    private String iddaStatusName;
    private String iddaStatusMessage;
    /**
     * tr: Yalnız {@code /check/plate}. IDDA'nın döndürdüğü RequestIdentifier. Code 0, Code 4 ve DB tekrarı dahil.
     * en: Only {@code /check/plate}. The RequestIdentifier IDDA returned, including Code 0, Code 4 and a database replay.
     */
    @JsonProperty("RequestIdentifier")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String requestIdentifier;
    /**
     * tr: Yalnız {@code /check/plate}. Code 4 və ya {@code ServiceRestrictedByPerson}. Mesaj metnine bakılmaz.
     * en: Only {@code /check/plate}. Code 4 or {@code ServiceRestrictedByPerson}. The message text is ignored.
     */
    @JsonProperty("isRestrict")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Boolean isRestrict;
    /** Partner ids where this car was serviced. */
    private List<String> servicedPartnerIds;
    /**
     * Branch ids for the badge photo.
     * Mobile: {@code GET /api/v1/photo/for/branch/badge-logo/get/{branchId}}.
     */
    private List<String> servicedBranchIds;
    private String resource;
    private BigDecimal allTimeCost;
    private Long engineTypeId;
    /** OTP-style: generate / prompt-field edit locked until this instant. */
    private LocalDateTime lockedUntil;
    /** Seconds left until unlock; 0 = not locked. Flutter countdown. */
    private Long remainingSeconds;

    /**
     * tr: Marka Kia ise true. Flutter çekiş UI / transmisyon picker için.
     * en: True when brand is Kia. Flutter uses this for drive UI / transmission picker.
     */
    @JsonProperty("isKia")
    private Boolean isKia;

    /**
     * tr: Marka Hyundai ise true.
     * en: True when the brand is Hyundai.
     */
    @JsonProperty("isHyundai")
    private Boolean isHyundai;

    /**
     * tr: Kia çekiş tipi seçildi mi. false iken araç resmi altında çekiş UI.
     * en: Whether Kia drive type was chosen. When false, show drive UI under the car image.
     */
    private Boolean driveIsSet;

    /**
     * tr: Seçilen çekiş {@code FWD|RWD|AWD}. Set değilse null.
     * en: Chosen drive {@code FWD|RWD|AWD}. Null when not set.
     */
    private String driveType;

    /**
     * tr: Yalnız {@code POST /drive-type}. Seçilen çekişin bilgi cümlesi. Sonraki GET bunu taşımaz.
     * en: Only {@code POST /drive-type}. Info sentence for the chosen drive. Later GETs do not carry it.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String info;

    /**
     * tr: Kia transmisyon varyantı seçildi mi. false iken Transmission fluid tıklanınca picker.
     * en: Whether Kia transmission variant was chosen. When false, tapping Transmission fluid opens the picker.
     */
    private Boolean transmissionVariantIsSet;

    /**
     * tr: Seçilen varyant {@code AT4|AT6_8|CVT_DCT|MANUAL}. VIN {@code transmissionType} değil.
     * en: Chosen variant {@code AT4|AT6_8|CVT_DCT|MANUAL}. Not the VIN {@code transmissionType}.
     */
    private String transmissionVariant;

    /**
     * tr: {@code POST /transmission-variant} ve {@code POST /timing-belt-choice}.
     *     Aktive edilen satırın {@code customer_service_records.id} değeri.
     *     Zincir seçilince {@code null}. Mobil bunu {@code PUT /update/record} gövdesindeki {@code recordId} olarak gönderir.
     * en: {@code POST /transmission-variant} and {@code POST /timing-belt-choice}.
     *     {@code customer_service_records.id} of the activated row.
     *     {@code null} when the choice is chain. Mobile sends it as {@code recordId} on {@code PUT /update/record}.
     */
    @JsonIgnore
    private Long recordId;

    /** tr: true iken JSON {@code recordId} yazar; değer null olsa da. / en: When true, JSON writes {@code recordId} even when the value is null. */
    @JsonIgnore
    private boolean recordIdIncluded;

    /**
     * tr: Dişli kayış / zincir sorusu soruldu mu.
     * en: Whether the timing belt vs chain question was answered.
     */
    private Boolean timingBeltChoiceIsSet;

    /**
     * tr: true = kayış (percentage aktif), false = zincir (percentage yok). Sorulmadıysa null.
     * en: true = belt (percentage active), false = chain (no percentage). Null when not asked.
     */
    private Boolean hasTimingBelt;

    /**
     * tr: JSON plakayı görüntü formatında verir. Kayıt bitişik kalabilir ({@code 00XX000} → {@code 00 XX 000}).
     * en: JSON returns the display plate. The stored value may stay concatenated ({@code 00XX000} → {@code 00 XX 000}).
     */
    public String getPlateNumber() {
        return PlateNumbers.format(plateNumber);
    }

    public void setPlateNumber(String plateNumber) {
        this.plateNumber = PlateNumbers.format(plateNumber);
    }

    /**
     * tr: Bu cevapta {@code recordId} alanı görünsün. Zincir için {@code null} geçilir.
     * en: Include {@code recordId} on this response. Pass {@code null} for chain.
     */
    public void includeRecordId(Long recordId) {
        this.recordId = recordId;
        this.recordIdIncluded = true;
    }

    @JsonAnyGetter
    public Map<String, Object> recordIdMember() {
        if (!recordIdIncluded) {
            return Map.of();
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("recordId", recordId);
        return body;
    }

    /**
     * tr: Değer yoksa JSON {@code ""} gider. Liste, VIN, plaka, ekle ve düzenle cevapları bu getter'dan çıkar.
     * en: A missing value goes out as {@code ""}. List, VIN, plate, add and edit responses serialize through this getter.
     */
    public String getTransmissionType() {
        return transmissionType == null || transmissionType.isBlank() ? "" : transmissionType;
    }
}
