package com.carland.carland_service.service.impl;

import com.carland.carland_service.dto.response.hyper.HyperServiceHistoryItemResponse;
import com.carland.carland_service.dto.response.hyper.HyperServiceLineResponse;
import com.carland.carland_service.dto.response.hyper.HyperServicePartResponse;
import com.carland.carland_service.dto.response.hyper.HyperVehicleByVinResponse;
import com.carland.carland_service.dto.response.VisitHistoryResponse;
import com.carland.carland_service.dto.response.MoneyResponse;
import com.carland.carland_service.dto.response.VisitServiceLineResponse;
import com.carland.carland_service.dto.response.VisitPartResponse;
import com.carland.carland_service.dto.response.VisitHistorySummaryResponse;
import com.carland.carland_service.dto.response.VisitHistoryItemResponse;
import com.carland.carland_service.entity.Branch;
import com.carland.carland_service.entity.Car;
import com.carland.carland_service.entity.Customer;
import com.carland.carland_service.entity.Partner;
import com.carland.carland_service.entity.Visit;
import com.carland.carland_service.entity.VisitPart;
import com.carland.carland_service.entity.VisitServiceLine;
import com.carland.carland_service.enums.MessagesLangValues;
import com.carland.carland_service.enums.PartnerId;
import com.carland.carland_service.enums.UserStatus;
import com.carland.carland_service.enums.ServiceTypeTranslation;
import com.carland.carland_service.exceptions.MissingFieldException;
import com.carland.carland_service.exceptions.ResourceNotFoundException;
import com.carland.carland_service.exceptions.UserNotFoundException;
import com.carland.carland_service.hyper.CarByVin;
import com.carland.carland_service.hyper.HyperVin;
import com.carland.carland_service.repository.BranchRepository;
import com.carland.carland_service.repository.CarRepository;
import com.carland.carland_service.repository.CustomerRepository;
import com.carland.carland_service.repository.VisitRepository;
import com.carland.carland_service.service.DistanceUnits;
import com.carland.carland_service.service.HyperMileageGuard;
import com.carland.carland_service.service.VisitDistance;
import com.carland.carland_service.service.HyperPercentageSyncService;
import com.carland.carland_service.service.ServicedBadgeIds;
import com.carland.carland_service.service.PartnerLookupService;
import com.carland.carland_service.service.RedisCacheService;
import com.carland.carland_service.service.VisitHistoryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * tr: VIN'e göre servis ziyareti geçmişini yöneten servistir; Redis miss'te Hyper API'den çeker,
 *     mevcut recordId'leri günceller (upsert), percentage senkronunu ve servicedPartnerIds güncellemesini
 *     tetikler. (Eski adı: CarVinHistoryServiceV2Impl)
 * en: Service managing service visit history by VIN; on Redis miss fetches Hyper, upserts existing
 *     recordIds, and triggers percentage sync plus servicedPartnerIds refresh.
 *     (Former name: CarVinHistoryServiceV2Impl)
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class VisitHistoryServiceImpl implements VisitHistoryService {

    private static final String CACHE_SOURCE = "cache";
    private static final String LIVE_SOURCE = "live";
    private static final PartnerId HYPER_PARTNER = PartnerId.HYPER;

    /**
     * Hyper GET/webhook {@code branchId} doluysa {@code visits.branch_id} o değerdir.
     * Bu id {@code branches} tablosunda varsa cevap odur. Yoksa veya kolon boşsa dealer yedeği:
     * Xəqani Express 13, Babək Ekspress 10, diğer Hyper yazısı 10.
     * Detailed panel ziyareti tamamlamada yazılan {@code branch_id} ile döner.
     * history:v2 7 gün ({@code RedisCacheService}). Webhook PUT gelmezse Hyper'a bu süreden önce gidilmez.
     * A Hyper GET/webhook {@code branchId} is stored on {@code visits.branch_id}.
     * The response uses that id when the row exists in {@code branches}. Otherwise, and when the column
     * is empty, the dealer fallback applies: Xəqani Express 13, Babək Ekspress 10, any other Hyper text 10.
     * A detailed panel visit returns the {@code branch_id} stored at completion.
     * history:v2 lives 7 days. Hyper is not called again before that unless a webhook PUT arrives.
     */
    private static final long HYPER_TEMPORARY_BRANCH_ID = ServicedBadgeIds.HYPER_TEMPORARY_BRANCH_ID;

    private static final ConcurrentHashMap<Long, Object> CAR_PERSIST_LOCKS = new ConcurrentHashMap<>();

    private final BranchRepository branchRepository;
    private final CarRepository carRepository;
    private final CarByVin carByVin;
    private final CustomerRepository customerRepository;
    private final VisitRepository visitRepository;
    private final HyperPercentageSyncService hyperPercentageSyncService;
    private final PartnerLookupService partnerLookupService;
    private final HyperTokenService hyperTokenService;
    private final RestTemplate restTemplate;
    private final RedisCacheService redisCacheService;
    private final com.carland.carland_service.service.commission.CommissionLedgerService commissionLedgerService;

    @Value("${hyper.auth.base-url}")
    private String hyperBaseUrl;

    /**
     * tr: VIN'e göre servis geçmişini döner. Parametreleri doğrular (eksikse MissingFieldException),
     *     aktif müşteriyi bulur (yoksa UserNotFoundException), aracın müşteriye ait olduğunu kontrol eder
     *     (değilse ResourceNotFoundException). Redis hit ise cache, miss ise Hyper'dan çekip visits'e upsert eder.
     * en: Returns service history by VIN. Validates parameters (MissingFieldException when missing),
     *     resolves the active customer (UserNotFoundException when absent), verifies car ownership
     *     (ResourceNotFoundException otherwise). Redis hit returns cache; miss fetches Hyper and upserts visits.
     */
    @Override
    @Transactional
    public VisitHistoryResponse getServiceHistoryByVin(String vin, String phoneNumber, String userIdHeader, String acceptLanguage) {
        log.info("[hist-debug] v2 getServiceHistoryByVin start | vin={} userId={}", vin, userIdHeader);
        if (vin == null || vin.isBlank() || phoneNumber == null || userIdHeader == null) {
            log.warn("[hist-debug] v2 missing field | vinBlank={} phoneNull={} userIdNull={}",
                    vin == null || vin.isBlank(), phoneNumber == null, userIdHeader == null);
            throw new MissingFieldException(MessagesLangValues.MISSING_BODY.getMessageByLang(acceptLanguage));
        }

        Customer customer = customerRepository.findByUserIdAndPhoneNumberAndStatus(
                Long.valueOf(userIdHeader), phoneNumber, UserStatus.ACTIVE.name());
        if (customer == null) {
            log.warn("[hist-debug] v2 customer not found | userId={}", userIdHeader);
            throw new UserNotFoundException(MessagesLangValues.USER_NOT_FOUND.getMessageByLang(acceptLanguage));
        }

        Car car = carByVin.findForCustomer(vin, customer);
        if (car == null) {
            log.warn("[hist-debug] v2 car not found for customer | vin={} userId={}", vin, userIdHeader);
            throw new ResourceNotFoundException(MessagesLangValues.CAR_NOT_FOUND.getMessageByLang(acceptLanguage));
        }

        return redisCacheService.getOrLoadHistoryV2(vin, acceptLanguage, () -> loadHistoryUncached(car, vin, acceptLanguage));
    }

    @Override
    @Transactional
    public VisitHistoryResponse getServiceHistoryForCar(Car car, String acceptLanguage) {
        if (car == null || car.getVin() == null || car.getVin().isBlank()) {
            throw new MissingFieldException(MessagesLangValues.MISSING_BODY.getMessageByLang(acceptLanguage));
        }
        String vin = car.getVin();
        return redisCacheService.getOrLoadHistoryV2(vin, acceptLanguage, () -> loadHistoryUncached(car, vin, acceptLanguage));
    }

    /**
     * tr: Kayıtlı ziyaretleri müşteri geçmişiyle aynı şube kuralıyla döner. Hyper ve Redis yok.
     * en: Returns stored visits with the same branch rule as customer history. No Hyper and no Redis.
     */
    @Override
    @Transactional(readOnly = true)
    public List<VisitHistoryItemResponse> listStoredByCar(Car car, String acceptLanguage) {
        if (car == null) {
            return List.of();
        }
        List<Visit> visits = visitRepository.findAllByCarOrderByLastServiceDateDescIdDesc(car);
        for (Visit visit : visits) {
            if (visit.getParts() != null) {
                visit.getParts().size();
            }
        }
        Map<Long, Partner> partnerById = loadPartnersForVisits(visits);
        Map<Long, Branch> branchById = loadStoredBranches(visits);
        Map<Long, Branch> dealerBranches = loadDealerBranches(visits, branchById);
        Branch hyperBranch = loadHyperTemporaryBranch(visits, branchById);
        return visits.stream()
                .map(visit -> mapVisit(visit, partnerById, acceptLanguage, hyperBranch, branchById, dealerBranches))
                .toList();
    }

    /**
     * tr: Admin araç listesi. Partner 1 ve şube 10; Hyper satırında branch_id boştur, o da sayılır.
     * en: Admin car list. Partner 1 and branch 10; a Hyper row has a null branch_id and still counts.
     */
    @Override
    public Set<Long> carIdsWithHyperBranchVisit(Collection<Long> carIds) {
        if (carIds == null || carIds.isEmpty()) {
            return Set.of();
        }
        return visitRepository.findCarIdsWithPartnerBranchOrNullBranch(
                carIds, HYPER_PARTNER.getId(), HYPER_TEMPORARY_BRANCH_ID);
    }

    private VisitHistoryResponse loadHistoryUncached(Car car, String vin, String acceptLanguage) {
        synchronized (lockForCar(car.getCarId())) {
            HyperVehicleByVinResponse hyperResponse = fetchHyperHistoryLenient(car, vin);
            int hyperCount = hyperResponse != null && hyperResponse.getServiceHistory() != null
                    ? hyperResponse.getServiceHistory().size() : 0;
            log.info("[hist-debug] v2 hyper fetch | carId={} vin={} hyperItems={}", car.getCarId(), vin, hyperCount);

            if (hyperResponse == null || hyperResponse.getServiceHistory() == null || hyperResponse.getServiceHistory().isEmpty()) {
                List<Visit> cachedVisits = loadCachedVisits(car);
                if (cachedVisits != null) {
                    hyperPercentageSyncService.syncFromVisits(car, cachedVisits);
                    refreshServicedPartnerIds(car);
                    log.info("[hist-debug] v2 hyper empty, returning db cache | carId={} visits={}",
                            car.getCarId(), cachedVisits.size());
                    return buildResponse(car, vin, CACHE_SOURCE, cachedVisits, acceptLanguage);
                }
                log.info("[hist-debug] v2 hyper empty | carId={} vin={}", car.getCarId(), vin);
                return buildResponse(car, vin, LIVE_SOURCE, Collections.emptyList(), acceptLanguage);
            }

            persistHyperVisits(car, hyperResponse.getServiceHistory());
            try {
                commissionLedgerService.refreshVin(car.getVin());
            } catch (RuntimeException ex) {
                log.warn("commission refresh failed | vin={} err={}", car.getVin(), ex.toString());
            }
            List<Visit> allVisits = visitRepository.findAllByCarOrderByLastServiceDateDescIdDesc(car);
            hyperPercentageSyncService.resyncFromVisits(car, allVisits);
            refreshServicedPartnerIds(car);
            redisCacheService.evictCarListAfterCommit(redisCacheService.ownerUserId(car));
            log.info("[hist-debug] v2 upserted visits | carId={} visits={}", car.getCarId(), allVisits.size());
            return buildResponse(car, vin, LIVE_SOURCE, allVisits, acceptLanguage);
        }
    }

    /**
     * tr: Ziyaretlerden partner ve şube rozet id'lerini yeniler. Değişiklik yoksa yazmaz.
     *     Yazar ve commit sonrası sahibin carlist:{owner}:* anahtarını siler.
     * en: Refreshes partner and branch badge ids from visits. Skips the write when nothing changed.
     *     After commit, drops carlist:{owner}:*.
     */
    private void refreshServicedPartnerIds(Car car) {
        if (!visitRepository.existsByCar(car)) {
            return;
        }

        List<Visit> allVisits = visitRepository.findAllByCarOrderByLastServiceDateDescIdDesc(car);
        if (!ServicedBadgeIds.applyIfChanged(car, allVisits)) {
            return;
        }

        carRepository.save(car);
        redisCacheService.evictCarListAfterCommit(redisCacheService.ownerUserId(car));
        log.info("Updated serviced badge ids | carId={} partnerIds={} branchIds={}",
                car.getCarId(), car.getServicedPartnerIds(), car.getServicedBranchIds());
    }

    /**
     * tr: Cache varsa ziyaretleri döner; araç için hiç ziyaret yoksa null döner (önce ucuz exists kontrolü).
     * en: Returns visits when cache exists; null when DB has no visits for this car (cheap exists check first).
     */
    private List<Visit> loadCachedVisits(Car car) {
        if (!visitRepository.existsByCar(car)) {
            return null;
        }
        return visitRepository.findAllByCarOrderByLastServiceDateDescIdDesc(car);
    }

    /**
     * tr: Ziyaret listesini API response modeline çevirir; partner bilgilerini toplu yükler ve özet üretir.
     * en: Converts the visit list into the API response model; bulk-loads partner info and builds the summary.
     */
    private VisitHistoryResponse buildResponse(Car car, String vin, String source, List<Visit> visits, String acceptLanguage) {
        Map<Long, Partner> partnerById = loadPartnersForVisits(visits);
        Map<Long, Branch> branchById = loadStoredBranches(visits);
        Map<Long, Branch> dealerBranches = loadDealerBranches(visits, branchById);
        Branch hyperBranch = loadHyperTemporaryBranch(visits, branchById);
        List<VisitHistoryItemResponse> items = visits.stream()
                .map(visit -> mapVisit(visit, partnerById, acceptLanguage, hyperBranch, branchById, dealerBranches))
                .toList();

        return VisitHistoryResponse.builder()
                .vin(vin)
                .source(source)
                .summary(buildSummary(items))
                .items(items)
                .distanceUnits(true)
                .build();
    }

    /**
     * tr: Ziyaret kalemlerinden toplam tutar ve servis sayısı özetini üretir; para birimi yoksa AZN varsayar.
     * en: Builds the total-amount and service-count summary from visit items; defaults currency to AZN.
     */
    private VisitHistorySummaryResponse buildSummary(List<VisitHistoryItemResponse> items) {
        BigDecimal total = items.stream()
                .map(item -> item.getAmount() != null ? item.getAmount().getAmount() : null)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        String currency = items.stream()
                .map(item -> item.getAmount() != null ? item.getAmount().getCurrency() : null)
                .filter(Objects::nonNull)
                .findFirst()
                .orElse("AZN");

        return VisitHistorySummaryResponse.builder()
                .serviceCount(items.size())
                .totalAmount(MoneyResponse.builder().amount(total).currency(currency).build())
                .build();
    }

    /**
     * tr: Ziyaretlerde geçen partner id'lerini (Hyper dahil) toplayıp partner kayıtlarını toplu yükler.
     * en: Collects partner ids referenced by the visits (including Hyper) and bulk-loads partner records.
     */
    private Map<Long, Partner> loadPartnersForVisits(List<Visit> visits) {
        Set<Long> partnerIds = visits.stream()
                .map(Visit::getServiceCenterId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(HashSet::new));
        partnerIds.add(HYPER_PARTNER.getId());
        return partnerLookupService.loadByIds(partnerIds);
    }

    /**
     * Kayıtlı şube tabloda varsa o döner. Yoksa dealer: Xəqani Express 13, Babək Ekspress 10, diğer Hyper yazısı 10.
     * A stored branch that exists in the table is returned. Otherwise dealer mapping applies:
     * Xəqani Express 13, Babək Ekspress 10, any other Hyper text 10.
     */
    private Branch shownBranch(Visit visit, Long partnerId, Branch hyperTemporaryBranch,
                               Map<Long, Branch> branchById, Map<Long, Branch> dealerBranches) {
        if (visit.getBranchId() != null) {
            Branch stored = branchById.get(visit.getBranchId());
            if (stored != null) {
                return stored;
            }
        }
        Long dealerBranchId = ServicedBadgeIds.temporaryDealerBranchId(visit.getDealer());
        if (dealerBranchId != null) {
            Branch mapped = dealerBranches.get(dealerBranchId);
            if (mapped != null) {
                return mapped;
            }
        }
        return hyperBranchFor(partnerId, hyperTemporaryBranch);
    }

    /**
     * tr: GEÇİCİ dealer adının şubesini yükler. Kayıtlı şube tabloda varsa sorgu yok.
     * en: Loads the branch for a TEMPORARY dealer name. No query when the stored branch row exists.
     */
    private Map<Long, Branch> loadDealerBranches(List<Visit> visits, Map<Long, Branch> storedBranches) {
        Set<Long> ids = new HashSet<>();
        for (Visit visit : visits) {
            if (storedBranch(visit, storedBranches) != null) {
                continue;
            }
            Long id = ServicedBadgeIds.temporaryDealerBranchId(visit.getDealer());
            if (id != null) {
                ids.add(id);
            }
        }
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, Branch> byId = new HashMap<>();
        for (Branch branch : branchRepository.findAllById(ids)) {
            byId.put(branch.getId(), branch);
        }
        return byId;
    }

    /**
     * tr: Detailed tamamlamada yazılmış {@code visits.branch_id} değerlerini bir kez okur.
     * en: Loads the {@code visits.branch_id} values written when a detailed branch completes a service.
     */
    private Map<Long, Branch> loadStoredBranches(List<Visit> visits) {
        Set<Long> branchIds = visits.stream()
                .map(Visit::getBranchId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(HashSet::new));
        if (branchIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Branch> branchById = new HashMap<>();
        for (Branch branch : branchRepository.findAllById(branchIds)) {
            branchById.put(branch.getId(), branch);
        }
        return branchById;
    }

    /**
     * GEÇİCİ. Partner 1 ve gösterilecek şube yoksa branch 10. Başka partnerde şube alanları boş kalır.
     * TEMPORARY. Partner 1 with no branch to show uses branch 10. Other partners leave the branch fields empty.
     */
    private Branch hyperBranchFor(Long partnerId, Branch hyperTemporaryBranch) {
        if (!HYPER_PARTNER.getId().equals(partnerId)) {
            return null;
        }
        return hyperTemporaryBranch;
    }

    /**
     * tr: Partner 1 ziyaretinde gösterilecek şube yoksa branch 10'u bir kez okur. Satır yoksa alanlar boş kalır.
     * en: Loads branch 10 once when a partner-1 visit has no branch to show. Missing row leaves the fields empty.
     */
    private Branch loadHyperTemporaryBranch(List<Visit> visits, Map<Long, Branch> storedBranches) {
        boolean hyper = visits.stream().anyMatch(visit ->
                storedBranch(visit, storedBranches) == null
                        && HYPER_PARTNER.getId().equals(
                        partnerLookupService.resolvePartnerId(visit.getServiceCenterId(), HYPER_PARTNER)));
        if (!hyper) {
            return null;
        }
        return branchRepository.findById(HYPER_TEMPORARY_BRANCH_ID).orElseGet(() -> {
            log.warn("TEMPORARY Hyper branch id={} not found; partner 1 history items keep null branch fields",
                    HYPER_TEMPORARY_BRANCH_ID);
            return null;
        });
    }

    private static Branch storedBranch(Visit visit, Map<Long, Branch> storedBranches) {
        if (visit.getBranchId() == null || storedBranches == null) {
            return null;
        }
        return storedBranches.get(visit.getBranchId());
    }

    /**
     * tr: Tek bir Visit entity'sini, partner ve çeviri bilgileriyle zenginleştirilmiş response modeline çevirir.
     * en: Maps a single Visit entity into the response model enriched with partner and translation info.
     */
    private VisitHistoryItemResponse mapVisit(Visit visit, Map<Long, Partner> partnerById, String acceptLanguage,
                                               Branch hyperTemporaryBranch, Map<Long, Branch> branchById,
                                               Map<Long, Branch> dealerBranches) {
        Long partnerId = partnerLookupService.resolvePartnerId(visit.getServiceCenterId(), HYPER_PARTNER);
        PartnerId enumPartner = PartnerId.fromId(partnerId).orElse(HYPER_PARTNER);
        String partnerName = partnerLookupService.resolvePartnerName(
                visit.getServiceCenterId(), visit.getServiceCenterName(), partnerById, enumPartner);
        Branch shownBranch = shownBranch(visit, partnerId, hyperTemporaryBranch, branchById, dealerBranches);

        List<String> serviceGroups = visit.getServiceGroups() == null
                ? Collections.emptyList()
                : ServiceTypeTranslation.translateList(visit.getServiceGroups(), acceptLanguage);

        return VisitHistoryItemResponse.builder()
                .id(visit.getId())
                .partnerRecordId(visit.getHyperRecordId())
                .type(ServiceTypeTranslation.translate(visit.getServiceType(), acceptLanguage))
                .serviceGroups(serviceGroups)
                .services(mapServiceLines(visit.getServices(), acceptLanguage))
                .date(visit.getLastServiceDate())
                .mileage(visit.getLastServiceMileage())
                .mileageMile(visit.getLastServiceMileageMile() != null
                        ? visit.getLastServiceMileageMile()
                        : DistanceUnits.kmToMile(visit.getLastServiceMileage()))
                .serviceCenterId(partnerId)
                .serviceCenterName(partnerName)
                .partner(partnerLookupService.toDataResponse(partnerById.get(partnerId), enumPartner))
                .dealer(visit.getDealer())
                .branchId(shownBranch == null ? null : shownBranch.getId())
                .branchName(shownBranch == null ? null : shownBranch.getName())
                .branchAddress(shownBranch == null ? null : shownBranch.getAddress())
                .lat(shownBranch == null ? null : shownBranch.getLat())
                .lng(shownBranch == null ? null : shownBranch.getLng())
                .cost(toMoney(visit.getCostAmount(), visit.getCostCurrency()))
                .amount(toMoney(visit.getFinalCostAmount(), visit.getFinalCostCurrency()))
                .invoiceNumber(visit.getInvoiceNumber())
                .parts(mapParts(visit.getParts()))
                .source(visit.getSource())
                .packageName(visit.getPackageName())
                .packagePrice(visit.getPackagePrice() == null ? null : toMoney(visit.getPackagePrice(), visit.getCostCurrency()))
                .discountPercent(visit.getDiscountPercent())
                .discount(discountOf(visit))
                .inspectionNote(historyInspectionNote(visit))
                .notes(visit.getNotes())
                .build();
    }

    /**
     * tr: Panel ziyaretinde tamir kutusuna şubenin tamamlama notu gider. Müşterinin book metni gitmez.
     *     Hyper satırında eski inspection notu durur.
     * en: A panel visit puts the branch completion note in the repair box. The customer's booking text stays out.
     *     A Hyper row keeps its stored inspection note.
     */
    static String historyInspectionNote(Visit visit) {
        if (visit == null) {
            return null;
        }
        boolean panel = visit.getBookingId() != null
                || (visit.getSource() != null && "panel".equalsIgnoreCase(visit.getSource().trim()));
        if (panel) {
            String note = visit.getNotes();
            return note == null || note.isBlank() ? null : note.trim();
        }
        return visit.getInspectionNote();
    }

    /**
     * tr: Ziyaretin servis satırlarını, servis gruplarını dile göre çevirerek response modeline dönüştürür.
     * en: Converts the visit's service lines to response models, translating service groups per language.
     */
    private List<VisitServiceLineResponse> mapServiceLines(List<VisitServiceLine> lines, String acceptLanguage) {
        if (lines == null || lines.isEmpty()) {
            return Collections.emptyList();
        }
        return lines.stream()
                .map(line -> {
                    List<String> lineGroups = line.getServiceGroups() == null
                            ? Collections.emptyList()
                            : ServiceTypeTranslation.translateList(line.getServiceGroups(), acceptLanguage);
                    return VisitServiceLineResponse.builder()
                            .serviceCode(line.getServiceCode())
                            .universalServiceId(line.getUniversalServiceId())
                            .serviceName(line.getServiceName())
                            .serviceGroups(lineGroups)
                            .cost(toMoney(line.getCostAmount(), line.getCostCurrency()))
                            .nextServiceDate(line.getNextServiceDate())
                            .nextServiceMileage(line.getNextServiceMileage())
                            .nextServiceMileageMile(line.getNextServiceMileageMile() != null
                                    ? line.getNextServiceMileageMile()
                                    : DistanceUnits.kmToMile(line.getNextServiceMileage()))
                            .kind(line.getKind())
                            .doneDate(line.getDoneDate())
                            .doneKm(line.getDoneKm())
                            .doneMile(line.getDoneMile() != null
                                    ? line.getDoneMile()
                                    : DistanceUnits.kmToMile(line.getDoneKm()))
                            .serviceAmount(line.getServiceAmount() == null ? null : toMoney(line.getServiceAmount(), line.getCostCurrency()))
                            .productName(line.getProductName())
                            .productQty(line.getProductQty())
                            .productAmount(line.getProductAmount() == null ? null : toMoney(line.getProductAmount(), line.getCostCurrency()))
                            .productDiscountPercent(line.getProductDiscountPercent())
                            .discountPercent(line.getDiscountPercent())
                            .finalAmount(line.getFinalAmount() == null ? null : toMoney(line.getFinalAmount(), line.getCostCurrency()))
                            .notes(line.getNotes())
                            .build();
                })
                .toList();
    }

    /**
     * tr: Ziyaretin parça kayıtlarını response modeline dönüştürür; liste boşsa boş liste döner.
     * en: Converts the visit's part records to response models; returns an empty list when none exist.
     */
    private List<VisitPartResponse> mapParts(List<VisitPart> parts) {
        if (parts == null || parts.isEmpty()) {
            return Collections.emptyList();
        }
        return parts.stream()
                .map(part -> VisitPartResponse.builder()
                        .name(part.getName())
                        .qty(part.getQty())
                        .unit(part.getUnit())
                        .price(part.getPrice())
                        .build())
                .toList();
    }

    /**
     * tr: Panel ziyarəti üçün ümumi endirim (cost − amount). Hyper ziyarətində null.
     * en: Total discount (cost − amount) for panel visits. Null for Hyper visits.
     */
    private MoneyResponse discountOf(Visit visit) {
        if (visit.getSource() == null || visit.getCostAmount() == null || visit.getFinalCostAmount() == null) {
            return null;
        }
        return toMoney(visit.getCostAmount().subtract(visit.getFinalCostAmount()), visit.getCostCurrency());
    }

    /**
     * tr: Tutar ve para biriminden MoneyResponse üretir; ikisi de null ise null döner, para birimi yoksa AZN kullanır.
     * en: Builds a MoneyResponse from amount and currency; returns null when both are null, defaults currency to AZN.
     */
    private MoneyResponse toMoney(BigDecimal amount, String currency) {
        if (amount == null && currency == null) {
            return null;
        }
        return MoneyResponse.builder()
                .amount(amount)
                .currency(currency != null ? currency : "AZN")
                .build();
    }

    /**
     * tr: Araç bazlı persist kilidini döner; aynı araç için eşzamanlı Hyper çekişini engeller.
     * en: Returns the per-car persist lock; prevents concurrent Hyper fetches for the same car.
     */
    private Object lockForCar(Long carId) {
        return CAR_PERSIST_LOCKS.computeIfAbsent(carId, id -> new Object());
    }

    /**
     * tr: Hyper çekişini yumuşatır; ağ/5xx/token hatasında null döner ki DB'deki ziyaretler kaybolmasın.
     * en: Softens the Hyper fetch; returns null on network/5xx/token errors so DB visits are still served.
     */
    private HyperVehicleByVinResponse fetchHyperHistoryLenient(Car car, String vin) {
        try {
            return fetchHyperHistory(vin);
        } catch (RuntimeException e) {
            log.warn("[hist-debug] v2 hyper fetch failed | carId={} vin={} err={}",
                    car.getCarId(), vin, e.toString());
            return null;
        }
    }

    /**
     * tr: Hyper API'den VIN'e göre araç servis geçmişini çeker; Hyper "vehicle_not_found" dönerse null,
     *     diğer 404'lerde exception fırlatır.
     * en: Fetches the vehicle service history by VIN from the Hyper API; returns null when Hyper responds
     *     "vehicle_not_found", rethrows other 404 errors.
     */
    private HyperVehicleByVinResponse fetchHyperHistory(String vin) {
        String token = hyperTokenService.getToken();
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.setAccept(List.of(MediaType.APPLICATION_JSON));
        HttpEntity<Void> entity = new HttpEntity<>(headers);

        String hyperVin = HyperVin.forHyperApi(vin);
        String url = hyperBaseUrl + "/partner/v1/vehicles/by-vin/" + (hyperVin != null ? hyperVin : vin);
        try {
            ResponseEntity<HyperVehicleByVinResponse> response = restTemplate.exchange(
                    url, HttpMethod.GET, entity, HyperVehicleByVinResponse.class
            );
            return response.getBody();
        } catch (HttpClientErrorException.NotFound e) {
            if (e.getResponseBodyAsString() != null && e.getResponseBodyAsString().contains("vehicle_not_found")) {
                return null;
            }
            throw e;
        }
    }

    /**
     * tr: Hyper'dan gelen ziyaret kayıtlarını Visit'e çevirip kaydeder. Aynı recordId varsa km/tutar/dealer/
     *     satır/parça Hyper anlık görüntüsüyle değiştirilir (GET snapshot replace; webhook PUT merge-add ayrıdır).
     *     Aynı yanıttaki mükerrer recordId atlanır. Aracın allTimeCost toplamı Hyper JSON toplamına çekilir.
     * en: Maps Hyper visit records to Visit entities and persists them. Existing recordIds are replaced
     *     (km, cost, dealer, lines, parts) from the Hyper snapshot (GET snapshot replace; webhook PUT
     *     merge-add is separate). Duplicate recordIds in the same response are skipped. allTimeCost is
     *     set to the Hyper JSON total.
     */
    private List<Visit> persistHyperVisits(Car car, List<HyperServiceHistoryItemResponse> items) {
        Set<Long> seenRecordIds = new HashSet<>();
        BigDecimal allTimeCost = BigDecimal.ZERO;

        Partner hyperPartner = partnerLookupService.find(HYPER_PARTNER).orElse(null);
        Long partnerId = HYPER_PARTNER.getId();
        String partnerName = hyperPartner != null ? hyperPartner.getName() : HYPER_PARTNER.getDefaultName();

        List<Visit> existingVisits = visitRepository.findAllByCarOrderByLastServiceDateDescIdDesc(car);
        Map<Long, Visit> existingByRecordId = existingVisits.stream()
                .filter(visit -> visit.getHyperRecordId() != null)
                .collect(Collectors.toMap(Visit::getHyperRecordId, visit -> visit, (a, b) -> a));
        // Panel ziyarətləri Hyper cavabında yoxdur; allTimeCost onları itirməsin.
        for (Visit visit : existingVisits) {
            if (visit.getHyperRecordId() == null && visit.getFinalCostAmount() != null) {
                allTimeCost = allTimeCost.add(visit.getFinalCostAmount());
            }
        }

        List<Visit> toSave = new ArrayList<>();

        for (HyperServiceHistoryItemResponse item : items) {
            if (item.getRecordId() == null) {
                log.warn("Skipping Hyper visit without recordId for carId={}", car.getCarId());
                continue;
            }
            if (!seenRecordIds.add(item.getRecordId())) {
                log.info("Skipping duplicate Hyper recordId in same response for carId={}: {}", car.getCarId(), item.getRecordId());
                continue;
            }

            allTimeCost = allTimeCost.add(resolveVisitFinalCost(item));

            Visit existing = existingByRecordId.get(item.getRecordId());
            if (existing != null) {
                applyHyperSnapshot(existing, item);
                toSave.add(existing);
            } else {
                toSave.add(mapHyperItemToVisit(car, item, partnerId, partnerName));
            }
        }

        List<Visit> persisted = toSave.isEmpty() ? List.of() : visitRepository.saveAll(toSave);

        car.setAllTimeCost(allTimeCost);
        carRepository.save(car);
        log.info("Updated allTimeCost for carId={} | total={} upserted={}", car.getCarId(), allTimeCost, persisted.size());

        return persisted.stream()
                .sorted(Comparator.comparing(Visit::getLastServiceDate, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(Visit::getId, Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());
    }

    /**
     * tr: Mevcut ziyaretin başlık alanlarını ve satır/parçalarını Hyper anlık görüntüsüyle değiştirir.
     *     serviceCenterId/Name ve editHistory dokunulmaz. Kayıtlı kilometre Hyper'dan yüksekse düşürülmez.
     * en: Replaces an existing visit's header fields and lines/parts from the Hyper snapshot.
     *     serviceCenterId/Name and editHistory are left unchanged. A stored mileage higher than Hyper's is kept.
     */
    private void applyHyperSnapshot(Visit visit, HyperServiceHistoryItemResponse item) {
        visit.setServiceType(item.getServiceType());
        visit.setLastServiceDate(item.getLastServiceDate());
        Integer incomingMileage = item.getLastServiceMileage();
        Integer keptMileage = HyperMileageGuard.keepIfNotLower(visit.getLastServiceMileage(), incomingMileage);
        if (incomingMileage != null && keptMileage != null && keptMileage > incomingMileage) {
            log.info("Keeping higher visit mileage over Hyper snapshot | recordId={} storedKm={} hyperKm={}",
                    item.getRecordId(), keptMileage, incomingMileage);
        }
        VisitDistance.visitKm(visit, keptMileage);
        visit.setInvoiceNumber(item.getInvoiceNumber());
        visit.setDealer(item.getDealer());
        if (item.getBranchId() != null) {
            visit.setBranchId(item.getBranchId());
        }
        visit.setCostAmount(item.getCost() != null ? item.getCost().getAmount() : null);
        visit.setCostCurrency(item.getCost() != null ? item.getCost().getCurrency() : null);
        visit.setFinalCostAmount(item.getFinalCost() != null ? item.getFinalCost().getAmount() : null);
        visit.setFinalCostCurrency(item.getFinalCost() != null ? item.getFinalCost().getCurrency() : null);
        visit.setServiceGroups(item.getServiceGroups() != null ? new ArrayList<>(item.getServiceGroups()) : new ArrayList<>());
        visit.setUpdatedAt(LocalDateTime.now());
        replaceVisitChildren(visit, item);
        HyperMileageGuard.stampLinesKeptAbove(visit, incomingMileage);
        log.info("Updated existing Hyper visit | carId={} recordId={} mileage={} finalCost={}",
                visit.getCar() != null ? visit.getCar().getCarId() : null,
                item.getRecordId(),
                visit.getLastServiceMileage(),
                visit.getFinalCostAmount());
    }

    /**
     * tr: orphanRemoval ile satır ve parçaları Hyper listesiyle birebir değiştirir (fazla satır düşer).
     * en: Replaces lines and parts 1:1 with the Hyper lists via orphanRemoval (extra rows are dropped).
     */
    private void replaceVisitChildren(Visit visit, HyperServiceHistoryItemResponse item) {
        if (visit.getServices() == null) {
            visit.setServices(new ArrayList<>());
        }
        if (visit.getParts() == null) {
            visit.setParts(new ArrayList<>());
        }
        visit.getServices().size();
        visit.getParts().size();
        visit.getServices().clear();
        visit.getParts().clear();

        if (item.getServices() != null) {
            for (HyperServiceLineResponse line : item.getServices()) {
                visit.addService(mapHyperLineToEntity(line));
            }
        }
        if (item.getParts() != null) {
            for (HyperServicePartResponse part : item.getParts()) {
                visit.addPart(mapHyperPartToEntity(part));
            }
        }
    }

    private VisitPart mapHyperPartToEntity(HyperServicePartResponse part) {
        return VisitPart.builder()
                .name(part.getName())
                .qty(part.getQty())
                .unit(part.getUnit())
                .build();
    }

    /**
     * tr: Ziyaretin toplam tutarını belirler: finalCost (indirim sonrası) esastır, yoksa cost'a düşer, o da yoksa 0.
     * en: Resolves the visit total: finalCost (post-discount) is authoritative; falls back to cost, else zero.
     */
    private BigDecimal resolveVisitFinalCost(HyperServiceHistoryItemResponse item) {
        if (item.getFinalCost() != null && item.getFinalCost().getAmount() != null) {
            return item.getFinalCost().getAmount();
        }
        if (item.getCost() != null && item.getCost().getAmount() != null) {
            return item.getCost().getAmount();
        }
        return BigDecimal.ZERO;
    }

    /**
     * tr: Tek bir Hyper kaydını, satırları ve parçaları dahil olmak üzere Visit entity'sine dönüştürür.
     * en: Maps a single Hyper record into a Visit entity, including its service lines and parts.
     */
    private Visit mapHyperItemToVisit(Car car, HyperServiceHistoryItemResponse item, Long partnerId, String partnerName) {
        Visit visit = Visit.builder()
                .car(car)
                .hyperRecordId(item.getRecordId())
                .serviceType(item.getServiceType())
                .lastServiceDate(item.getLastServiceDate())
                .lastServiceMileage(item.getLastServiceMileage())
                .lastServiceMileageMile(DistanceUnits.kmToMile(item.getLastServiceMileage()))
                .invoiceNumber(item.getInvoiceNumber())
                .dealer(item.getDealer())
                .branchId(item.getBranchId())
                .serviceCenterId(partnerId)
                .serviceCenterName(partnerName)
                .costAmount(item.getCost() != null ? item.getCost().getAmount() : null)
                .costCurrency(item.getCost() != null ? item.getCost().getCurrency() : null)
                .finalCostAmount(item.getFinalCost() != null ? item.getFinalCost().getAmount() : null)
                .finalCostCurrency(item.getFinalCost() != null ? item.getFinalCost().getCurrency() : null)
                .serviceGroups(item.getServiceGroups() != null ? new ArrayList<>(item.getServiceGroups()) : new ArrayList<>())
                .build();

        if (item.getServices() != null) {
            for (HyperServiceLineResponse line : item.getServices()) {
                visit.addService(mapHyperLineToEntity(line));
            }
        }
        if (item.getParts() != null) {
            for (HyperServicePartResponse part : item.getParts()) {
                visit.addPart(mapHyperPartToEntity(part));
            }
        }

        return visit;
    }

    /**
     * tr: Hyper servis satırını VisitServiceLine entity'sine çevirir; universalServiceId'yi normalize eder.
     * en: Maps a Hyper service line to a VisitServiceLine entity; normalizes the universalServiceId.
     */
    private VisitServiceLine mapHyperLineToEntity(HyperServiceLineResponse line) {
        return VisitServiceLine.builder()
                .serviceCode(line.getServiceCode())
                .serviceName(line.getServiceName())
                .universalServiceId(normalizeUniversalServiceId(line.getUniversalServiceId()))
                .serviceGroups(line.getServiceGroups() != null ? new ArrayList<>(line.getServiceGroups()) : new ArrayList<>())
                .costAmount(line.getCost() != null ? line.getCost().getAmount() : null)
                .costCurrency(line.getCost() != null ? line.getCost().getCurrency() : null)
                .nextServiceDate(line.getNextServiceDate())
                .nextServiceMileage(line.getNextServiceMileage())
                .nextServiceMileageMile(DistanceUnits.kmToMile(line.getNextServiceMileage()))
                .build();
    }

    /**
     * tr: Hyper'ın universalServiceId değerini ham haliyle korur; sadece trim'ler ve "other" placeholder'ını null'a çevirir.
     *     (Dikkat: webhook ingest tarafındaki normalize boş string döner — davranış bilinçli olarak korunmuştur.)
     * en: Keeps Hyper's universalServiceId raw; only trims and maps the explicit "other" placeholder to null.
     *     (Note: the webhook ingest normalize returns an empty string — behavior intentionally preserved.)
     */
    private String normalizeUniversalServiceId(String raw) {
        if (raw == null || raw.isBlank() || "other".equalsIgnoreCase(raw.trim())) {
            return null;
        }
        return raw.trim();
    }
}
