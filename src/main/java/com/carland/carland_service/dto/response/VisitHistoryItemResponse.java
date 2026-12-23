package com.carland.carland_service.dto.response;

import com.carland.carland_service.dto.response.PartnerDataResponse;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * tr: Ziyaret (visit) geçmişindeki tek bir servis ziyaretini (tarih, km, servis satırları, parçalar, tutar) temsil eden yanıt DTO'su; VisitHistoryResponse içinde döner.
 * en: Response DTO representing a single service visit in the visit history (date, mileage, service lines, parts, amount); returned inside VisitHistoryResponse.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VisitHistoryItemResponse {
    private Long id;
    private Long partnerRecordId;
    private String type;
    private List<String> serviceGroups;
    private List<VisitServiceLineResponse> services;
    private LocalDate date;
    private Integer mileage;
    private Integer mileageMile;
    /** Same as {@link #partner}.{@code id} — kept for mobile contract compatibility. */
    private Long serviceCenterId;
    private String serviceCenterName;
    private PartnerDataResponse partner;
    private String dealer;

    /*
     * visits.branch_id branches tablosunda varsa bu alanlar o şubedir.
     * Id yoksa veya kolon boşsa dealer yedeği: Xəqani Express 13, Babək Ekspress ve diğer Hyper yazısı 10.
     * These fields are the stored branch when that id exists in branches.
     * A missing id, and an empty column, use the dealer fallback:
     * Xəqani Express 13, Babək Ekspress and any other Hyper text 10.
     */
    private Long branchId;
    private String branchName;
    /** {@code branches.address} of the same branch as {@link #branchId}. */
    private String branchAddress;
    private Double lat;
    private Double lng;
    private MoneyResponse amount;
    /** Pre-discount visit cost from Hyper {@code cost}. */
    private MoneyResponse cost;
    private String invoiceNumber;
    private List<VisitPartResponse> parts;

    /*
     * Partner panel ("Xidməti tamamla") visits only. Mobile "Service summary":
     * Package = packageName/packagePrice, Individual services = services[kind in (package, individual, one_time)],
     * Products = parts, Inspection & repair = inspectionNote + services[kind = inspection].
     * On a panel visit inspectionNote is the branch completion note (visits.notes), not the customer's booking text.
     * Subtotal = cost, Discount = discount, Total = amount.
     */

    /** "panel" for partner-panel visits; null for Hyper. */
    private String source;
    private String packageName;
    private MoneyResponse packagePrice;
    /** Overall % applied after line discounts. */
    private BigDecimal discountPercent;
    /** cost − amount (all discounts together). */
    private MoneyResponse discount;
    /** Panel: branch completion note. Hyper: stored inspection note. */
    private String inspectionNote;
    /** Operator note for the whole visit (panel completion). */
    private String notes;
}
