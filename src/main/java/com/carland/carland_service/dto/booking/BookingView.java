package com.carland.carland_service.dto.booking;

import com.carland.carland_service.util.PlateNumberSerializer;
import com.carland.carland_service.util.PlateNumbers;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BookingView {
    Long bookingId;
    String ref;
    String status;
    String bookingMode;
    Long branchId;
    Long partnerId;
    Long slotId;
    String day;
    String start;
    String end;
    String timezone;
    String vin;
    Long carId;
    String customerName;
    String phone;
    Long customerUserId;
    @JsonSerialize(using = PlateNumberSerializer.class)
    String plateNumber;
    String carBrand;
    String carModel;
    /** tr: Book anı araç kopyası (hover). / en: Booking-time vehicle copy (hover). */
    CarResponseForSlotPanel car;
    String cancelReasonCode;
    String cancelNote;
    BookingCanceledReasonView canceledReason;
    String startsAt;
    String branchName;
    /** webhook | detailed. Set for the admin board. Omitted on older callers that leave it null. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    String completionMode;
    String branchAddress;
    String partnerName;
    String logoUrl;
    List<String> serviceKeys;
    String packageName;
    Integer packagePrice;
    List<BookingServiceLineView> individualServices;
    BookingInspectionView inspection;
    String serviceLabel;
    Integer priceMin;
    Integer priceMax;
    /** tr: GEÇİCİ ödəniş siyahısı. Boş olanda yoxdur. / en: TEMPORARY paid-amount list. Absent when empty. */
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    List<BigDecimal> paidAmounts;
    String currency;
    /** tr: Promo ile gelen rezervasyon. Boşsa işaret yok. / en: Booking that arrived with a promo. Blank means no mark. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    String promoCode;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    String discountType;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    BigDecimal discountValue;
    String unit;
    Integer unreadCount;
    /** tr: Rezervasyon satırının yazıldığı an. / en: When the booking row was saved. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    String createdAt;

    /** tr: Sorğunun qəbul anı. / en: When the request was accepted. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    String acceptedTime;

    /** tr: Xidmətin tamamlanma anı. / en: When the service was completed. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    String completedTime;

    /** tr: Sorğunun rədd anı. / en: When the request was rejected. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    String rejectedTime;

    /** tr: Randevu başlanğıcı, UTC. / en: Appointment start, UTC. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    String appointmentAt;

    /** tr: Status zaman xətti. Köhnə sətirdə saat yoxdursa at boş qalır. / en: Status timeline. A missing stamp leaves at empty. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    java.util.List<BookingTimelineItem> timeline;

    /**
     * tr: Aracın VIN-indəki cari müştəri durumu. new və ya old. Sətir yoxdursa boş.
     * en: Current customer status on the car VIN. new or old. Empty when that row is missing.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    String customerStatus;

    /**
     * tr: null köhnə rezerv. false ekranı göstər (feedback id ilə birlikdə). true reaksiya verilib.
     * en: null is a legacy booking. false shows the screen together with the feedback id. true means the customer reacted.
     */
    Boolean feedbackReacted;
    Long bookingFeedbackId;
    /** sent, seen, rejected, submitted */
    String feedbackVisibility;

    /**
     * tr: Mobil partner listesinde gün grubunun ilk hali. true açık, false kapalı.
     *     Müşteri cevabında yok.
     * en: Initial open/closed state of the day group on the partner mobile list.
     *     true is open, false is closed. Absent on the customer response.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    Boolean partnerUiOpenClosedState;

    /** tr: Görüntü formatı. / en: Display format. */
    public String getPlateNumber() {
        return PlateNumbers.format(plateNumber);
    }

    public void setPlateNumber(String plateNumber) {
        this.plateNumber = PlateNumbers.format(plateNumber);
    }
}
