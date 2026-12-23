package com.carland.carland_service.dto.booking;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BookingIndividualServiceView {
    Long id;
    String code;
    String name;
    /** Bu filialın «Ən çox seçilən» bayrağı. Boş qalsa false. */
    Boolean mostSelected;
    Integer priceMin;
    /** Nisbətən mürəkkəb (price_medium), qəpik. Səviyyə boşdursa null. */
    Integer priceMid;
    Integer priceMax;
    String currency;
    String unit;
    /**
     * GET /service/percentages ile aynı hesap. Km ve ay yüzdesi ikisi de varsa erken biten.
     * Biri yoksa olan. İkisi de yoksa null.
     */
    Integer individualServiceMappedPercentage;
    /** Yüzde hesaplanamadığında gösterilen cümle. */
    String percentageNote;
    /** Kalan km. Percentages ile aynı: nextServiceKm − araç km, 0’ın altına inmez. Araç veya kayıt yoksa null. */
    Integer remainingKm;
    Integer remainingMile;
    /** Sonraki servise kalan gün. Percentages remainingMonths ile aynı sayı. Araç veya tarih yoksa null. */
    Integer remainingMonth;
    /** CAR_SERVICE eşleşmesinde true. Alan yoksa istemci false okur. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    Boolean preselected;
    /** Gönderilen percentages serviceId. Yalnız işaretli satırda durur. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    Long catalogServiceId;
}
