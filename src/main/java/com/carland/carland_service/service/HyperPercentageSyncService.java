package com.carland.carland_service.service;

import com.carland.carland_service.entity.VisitServiceLine;
import com.carland.carland_service.entity.Visit;
import com.carland.carland_service.entity.Car;
import com.carland.carland_service.entity.Percentage;
import com.carland.carland_service.entity.ServiceEntity;
import com.carland.carland_service.enums.HyperServiceMapping;
import com.carland.carland_service.enums.PercentageStatus;
import com.carland.carland_service.repository.PercentageRepository;
import com.carland.carland_service.repository.ServiceEntityRepository;
import com.carland.carland_service.repository.VisitRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Applies Hyper (partner) service history onto a car's percentages.
 *
 * tr: Hyper (partner) servis geçmişini aracın bakım yüzdelerine uygular: her yüzde için en güncel
 *     eşleşen ziyaret satırını bulur, son/sonraki servis tarih-km bilgilerini ve km/ay yüzdelerini
 *     hesaplayıp EDITED_BY_PARTNER durumuyla kaydeder.
 * en: Applies Hyper (partner) service history onto a car's percentages: finds the latest matching
 *     visit line per percentage, computes last/next service date-km values and km/month percentages,
 *     and persists them with the EDITED_BY_PARTNER status.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class HyperPercentageSyncService {

    private final PercentageRepository percentageRepository;
    private final VisitRepository visitRepository;
    private final ServiceEntityRepository serviceEntityRepository;
    private final ReminderNoticeLedger reminderNoticeLedger;

    public record PartnerLineSnapshot(
            LocalDate lastServiceDate,
            Integer lastServiceKm,
            LocalDate nextServiceDate,
            Integer nextServiceKm
    ) {
    }

    /**
     * tr: Verilen ziyaret listesini aracın yüzdelerine uygular (zorla yeniden uygulama yapmaz;
     *     EDITED_BY_PARTNER / EDITED_BY_CUSTOMER ve daha yeni visit'i olmayan yüzdeler atlanır).
     * en: Applies the given list of visits onto the car's percentages (no forced reapply;
     *     EDITED_BY_PARTNER / EDITED_BY_CUSTOMER without a newer visit are skipped).
     */
    public void syncFromVisits(Car car, List<Visit> visits) {
        syncInternal(car, visits, false);
    }

    /**
     * tr: Ziyaret listesini yüzdelere zorla yeniden uygular (EDITED_BY_PARTNER aynı recordId olsa bile).
     *     EDITED_BY_CUSTOMER aynı/eski visit ile ezilmez; yalnızca daha yeni partner visit gelir.
     *     Aynı Hyper kaydı kendi next değerini tazeleyebilir; daha düşük last km karttaki son km'yi geri alamaz.
     * en: Force-reapplies the visit list onto percentages even when already EDITED_BY_PARTNER for the
     *     same recordId. EDITED_BY_CUSTOMER is kept until a newer partner visit arrives.
     *     The same Hyper record may refresh its own next values; a lower last km cannot roll the card back.
     */
    public void resyncFromVisits(Car car, List<Visit> visits) {
        syncInternal(car, visits, true);
    }

    /**
     * tr: Tek bir ziyareti zorla yeniden uygulama modunda senkronlar; ziyaret null ise hiçbir şey yapmaz.
     *     Bu servis için daha yeni bir satır varsa uygulamayı atlar.
     * en: Syncs a single visit in forced-reapply mode; does nothing when the visit is null.
     *     Skips applying if a newer line exists for the same service.
     */
    public void syncFromVisit(Car car, Visit visit) {
        if (visit == null) {
            return;
        }
        syncInternal(car, List.of(visit), true);
    }

    /**
     * tr: Bu ziyaret bir hizmeti artık taşımıyorsa ve kartı en son bu ziyaret yazdıysa kartı düzeltir.
     *     Arabada daha eski bir ziyaret aynı hizmeti tutuyorsa kart oraya iner. Tek kayıt buysa kart
     *     CREATED olur. Müşterinin elle düzeltmesi ve başka ziyaretin yazdığı kart durur.
     *     Hizmet yeni servis koduyla hâlâ listedeyse bu bir silme sayılmaz.
     * en: When this visit no longer carries a service and it was the visit that last wrote the card,
     *     the card is corrected. An older visit that still has the service takes the card. If this was
     *     the only record, the card returns to CREATED. A customer edit and a card written by another
     *     visit stay. A service still listed under a new service code is not a removal.
     */
    public void reconcileRemovedServices(Car car, Visit visit) {
        if (car == null || visit == null || visit.getHyperRecordId() == null) {
            return;
        }
        String recordId = String.valueOf(visit.getHyperRecordId());
        List<Percentage> percentages = percentageRepository.findAllByCarId(car.getCarId());
        if (percentages.isEmpty()) {
            return;
        }
        Map<Long, ServiceEntity> servicesById = serviceEntityRepository.findAllById(
                        percentages.stream()
                                .map(Percentage::getServiceId)
                                .filter(Objects::nonNull)
                                .collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(ServiceEntity::getId, s -> s, (a, b) -> a));
        List<Visit> otherVisits = visitRepository.findAllByCarOrderByLastServiceDateDescIdDesc(car).stream()
                .filter(candidate -> !recordId.equals(recordIdOf(candidate)))
                .toList();
        List<Percentage> toSave = new ArrayList<>();
        for (Percentage percentage : percentages) {
            String nameEn = resolveServiceNameEn(percentage, servicesById);
            if (!StringUtils.hasText(nameEn)) {
                continue;
            }
            if (visitHasService(visit, nameEn)) {
                continue;
            }
            if (!recordId.equals(percentage.getPartnerRecordId())) {
                continue;
            }
            PercentageStatus current = PercentageStatus.fromStored(percentage.getStatus());
            if (current == PercentageStatus.EDITED_BY_CUSTOMER || current == PercentageStatus.DEACTIVATED) {
                continue;
            }
            Optional<HyperServiceMatch> older = findLatestMatch(nameEn, otherVisits).filter(this::hasUsableData);
            if (older.isPresent()) {
                HyperServiceMatch match = older.get();
                if (applyPartnerData(car, percentage, match, recordIdOf(match.visit()))) {
                    toSave.add(percentage);
                }
                continue;
            }
            clearPartnerWrite(percentage);
            toSave.add(percentage);
        }
        if (!toSave.isEmpty()) {
            percentageRepository.saveAll(toSave);
        }
    }

    private boolean visitHasService(Visit visit, String nameEn) {
        if (visit.getServices() == null) {
            return false;
        }
        for (VisitServiceLine line : visit.getServices()) {
            if (HyperServiceMapping.matches(line.getUniversalServiceId(), nameEn)) {
                return true;
            }
        }
        return false;
    }

    private void clearPartnerWrite(Percentage percentage) {
        reminderNoticeLedger.forgetMaintenance(percentage.getId());
        percentage.setLastServiceDate(null);
        percentage.setLastServiceKm(null);
        percentage.setLastServiceMile(null);
        percentage.setNextServiceDate(null);
        percentage.setNextServiceKm(null);
        percentage.setNextServiceMile(null);
        percentage.setRemainingKm(null);
        percentage.setRemainingMile(null);
        percentage.setRemainingMonths(null);
        percentage.setKmPercentage(null);
        percentage.setMonthPercentage(null);
        percentage.setPartnerRecordId(null);
        percentage.setLastPartnerSyncAt(null);
        percentage.setStatus(PercentageStatus.CREATED.name());
    }

    /**
     * Read-only: best matching partner visit line for list display (CREATED percentages).
     *
     * tr: Salt-okunur: liste görünümü için (CREATED durumundaki yüzdeler) servise en iyi eşleşen
     *     partner ziyaret satırının son/sonraki servis tarih-km özetini döner; servis adı boşsa
     *     veya kullanılabilir veri yoksa Optional.empty döner.
     * en: Read-only: returns the last/next service date-km snapshot of the best matching partner
     *     visit line for list display (CREATED percentages); returns Optional.empty when the
     *     service name is blank or no usable data exists.
     */
    public Optional<PartnerLineSnapshot> findBestPartnerLineForService(
            Car car,
            String serviceNameEn,
            Long intervalKm,
            Integer intervalMonth
    ) {
        List<Visit> visits = visitRepository.findAllByCarOrderByLastServiceDateDescIdDesc(car);
        return findBestPartnerLineForService(car, serviceNameEn, intervalKm, intervalMonth, visits);
    }

    /**
     * tr: Ziyaret listesi dışarıdan verilir — yüzde döngüsünde N+1 visit SELECT olmasın.
     * en: Visits are supplied by the caller — avoids N+1 visit SELECTs in the percentage loop.
     */
    public Optional<PartnerLineSnapshot> findBestPartnerLineForService(
            Car car,
            String serviceNameEn,
            Long intervalKm,
            Integer intervalMonth,
            List<Visit> visits
    ) {
        if (!StringUtils.hasText(serviceNameEn)) {
            return Optional.empty();
        }
        List<Visit> safeVisits = visits == null ? List.of() : visits;
        Optional<PartnerLineSnapshot> snapshot = findLatestMatch(serviceNameEn.trim(), safeVisits)
                .filter(this::hasUsableData)
                .map(match -> toSnapshot(match, intervalKm, intervalMonth));
        log.info("[hist-debug] partner line lookup | carId={} nameEn={} visitCount={} match={}",
                car.getCarId(), serviceNameEn, safeVisits.size(), snapshot.isPresent());
        return snapshot;
    }

    private void syncInternal(Car car, List<Visit> visits, boolean forceReapply) {
        if (visits == null || visits.isEmpty()) {
            return;
        }

        List<Visit> allVisits = forceReapply
                ? visitRepository.findAllByCarOrderByLastServiceDateDescIdDesc(car)
                : visits;

        List<Percentage> percentages = percentageRepository.findAllByCarId(car.getCarId());
        Map<Long, ServiceEntity> servicesById = serviceEntityRepository.findAllById(
                        percentages.stream()
                                .map(Percentage::getServiceId)
                                .filter(Objects::nonNull)
                                .collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(ServiceEntity::getId, s -> s, (a, b) -> a));
        List<Percentage> toSave = new ArrayList<>();
        for (Percentage percentage : percentages) {
            String nameEn = resolveServiceNameEn(percentage, servicesById);
            if (!StringUtils.hasText(nameEn)) {
                continue;
            }
            if (!StringUtils.hasText(percentage.getServiceNameEn())) {
                percentage.setServiceNameEn(nameEn);
            }

            Optional<HyperServiceMatch> matchOpt = findLatestMatch(nameEn, visits);
            if (matchOpt.isEmpty()) {
                continue;
            }
            HyperServiceMatch match = matchOpt.get();

            if (forceReapply) {
                Optional<HyperServiceMatch> globalBest = findLatestMatch(nameEn, allVisits);
                if (globalBest.isEmpty() || !isSameServiceLine(globalBest.get(), match)) {
                    log.info(
                            "Skipping percentage sync — a newer line exists for this service | carId={}, nameEn={}, recordId={}",
                            car.getCarId(),
                            nameEn,
                            recordIdOf(match.visit())
                    );
                    continue;
                }
            }

            if (!hasUsableData(match)) {
                continue;
            }

            PercentageStatus current = PercentageStatus.fromStored(percentage.getStatus());
            String matchedRecordId = recordIdOf(match.visit());

            boolean sameRecord = matchedRecordId != null
                    && matchedRecordId.equals(percentage.getPartnerRecordId());
            // Customer next edit wins over the same/older Hyper dump; a newer partner visit wins.
            if (current == PercentageStatus.EDITED_BY_CUSTOMER
                    && (sameRecord || !isNewerThanApplied(match.visit(), percentage))) {
                log.info(
                        "Skipping percentage sync — customer edit kept until newer partner visit | carId={}, nameEn={}, recordId={}, forced={}",
                        car.getCarId(),
                        nameEn,
                        matchedRecordId,
                        forceReapply
                );
                continue;
            }
            if (!forceReapply && current == PercentageStatus.EDITED_BY_PARTNER) {
                if (sameRecord || !isNewerThanApplied(match.visit(), percentage)) {
                    continue;
                }
            }
            // A forced history reload still must not roll a newer panel write back to an older visit.
            // The same Hyper record may refresh its own next values. A lower last km is refused in applyPartnerData.
            if (forceReapply && current == PercentageStatus.EDITED_BY_PARTNER
                    && !sameRecord && !isNewerThanApplied(match.visit(), percentage)) {
                log.info(
                        "Skipping percentage sync — stored service is newer | carId={}, nameEn={}, recordId={}",
                        car.getCarId(),
                        nameEn,
                        matchedRecordId
                );
                continue;
            }

            if (!applyPartnerData(car, percentage, match, matchedRecordId)) {
                continue;
            }
            toSave.add(percentage);
            log.info("Synced percentage from Hyper | carId={}, nameEn={}, percentageId={}, recordId={}, forced={}",
                    car.getCarId(), nameEn, percentage.getId(), matchedRecordId, forceReapply);
        }
        if (!toSave.isEmpty()) {
            percentageRepository.saveAll(toSave);
        }
    }

    private String resolveServiceNameEn(Percentage percentage, Map<Long, ServiceEntity> servicesById) {
        if (StringUtils.hasText(percentage.getServiceNameEn())) {
            return percentage.getServiceNameEn().trim();
        }
        if (percentage.getServiceId() == null) {
            return null;
        }
        ServiceEntity service = servicesById.get(percentage.getServiceId());
        if (service == null || !StringUtils.hasText(service.getNameEn())) {
            return null;
        }
        return service.getNameEn().trim();
    }

    private PartnerLineSnapshot toSnapshot(HyperServiceMatch match, Long intervalKm, Integer intervalMonth) {
        Visit visit = match.visit();
        VisitServiceLine line = match.line();

        LocalDate lastServiceDate = doneDate(match);
        Integer lastServiceKm = doneKm(match);

        Integer nextServiceKm = resolveNextServiceKm(line.getNextServiceMileage(), lastServiceKm, intervalKm);

        LocalDate nextServiceDate = usableNextDate(line.getNextServiceDate(), lastServiceDate, intervalMonth);

        return new PartnerLineSnapshot(lastServiceDate, lastServiceKm, nextServiceDate, nextServiceKm);
    }

    private boolean isSameServiceLine(HyperServiceMatch a, HyperServiceMatch b) {
        if (!Objects.equals(recordIdOf(a.visit()), recordIdOf(b.visit()))) {
            return false;
        }
        String aUniversal = a.line().getUniversalServiceId();
        String bUniversal = b.line().getUniversalServiceId();
        if (aUniversal != null && bUniversal != null) {
            return aUniversal.trim().equalsIgnoreCase(bUniversal.trim());
        }
        return Objects.equals(a.line().getServiceCode(), b.line().getServiceCode());
    }

    private Optional<HyperServiceMatch> findLatestMatch(String nameEn, List<Visit> visits) {
        HyperServiceMatch best = null;

        for (Visit visit : visits) {
            if (visit.getServices() == null) {
                continue;
            }
            for (VisitServiceLine line : visit.getServices()) {
                if (!HyperServiceMapping.matches(line.getUniversalServiceId(), nameEn)) {
                    continue;
                }
                if (best == null || isNewerVisit(visit, best.visit())) {
                    best = new HyperServiceMatch(visit, line);
                }
            }
        }

        return Optional.ofNullable(best);
    }

    private boolean hasUsableData(HyperServiceMatch match) {
        Visit visit = match.visit();
        VisitServiceLine line = match.line();
        return visit.getLastServiceDate() != null
                || visit.getLastServiceMileage() != null
                || line.getDoneDate() != null
                || line.getDoneKm() != null
                || line.getNextServiceDate() != null
                || line.getNextServiceMileage() != null;
    }

    private boolean isNewerVisit(Visit candidate, Visit currentBest) {
        LocalDate candidateDate = candidate.getLastServiceDate();
        LocalDate bestDate = currentBest.getLastServiceDate();

        if (candidateDate == null && bestDate == null) {
            return compareById(candidate, currentBest) > 0;
        }
        if (candidateDate == null) {
            return false;
        }
        if (bestDate == null) {
            return true;
        }

        int dateCompare = candidateDate.compareTo(bestDate);
        if (dateCompare != 0) {
            return dateCompare > 0;
        }
        return compareById(candidate, currentBest) > 0;
    }

    private int compareById(Visit a, Visit b) {
        if (a.getId() == null || b.getId() == null) {
            return 0;
        }
        return Long.compare(a.getId(), b.getId());
    }

    private boolean isNewerThanApplied(Visit visit, Percentage percentage) {
        LocalDate visitDate = visit.getLastServiceDate();
        LocalDate appliedDate = percentage.getLastServiceDate();

        if (visitDate == null) {
            return false;
        }
        if (appliedDate == null) {
            return true;
        }
        int cmp = visitDate.compareTo(appliedDate);
        if (cmp != 0) {
            return cmp > 0;
        }
        Integer visitKm = visit.getLastServiceMileage();
        Integer appliedKm = percentage.getLastServiceKm();
        if (visitKm == null) {
            return false;
        }
        return appliedKm == null || visitKm > appliedKm;
    }

    /** @return false when the Hyper snapshot must not be written onto the percentage */
    private boolean applyPartnerData(Car car, Percentage percentage, HyperServiceMatch match, String matchedRecordId) {
        Visit visit = match.visit();
        VisitServiceLine line = match.line();
        LocalDate previousLastDate = percentage.getLastServiceDate();
        Integer previousLastKm = percentage.getLastServiceKm();
        LocalDate previousNextDate = percentage.getNextServiceDate();
        Integer previousNextKm = percentage.getNextServiceKm();

        LocalDate lastServiceDate = doneDate(match);
        Integer lastServiceKm = doneKm(match);

        // Same Hyper record must not put a corrected last km back to the lower snapshot.
        // A newer record still applies above, including a lower mileage on that newer visit.
        if (matchedRecordId != null
                && matchedRecordId.equals(percentage.getPartnerRecordId())
                && lastServiceKm != null
                && percentage.getLastServiceKm() != null
                && lastServiceKm < percentage.getLastServiceKm()) {
            log.info(
                    "Keeping local last km — Hyper snapshot is lower | carId={}, percentageId={}, recordId={}, storedKm={}, hyperKm={}",
                    car.getCarId(),
                    percentage.getId(),
                    matchedRecordId,
                    percentage.getLastServiceKm(),
                    lastServiceKm
            );
            if (HyperMileageGuard.raiseVisitMileage(visit, line, percentage.getLastServiceKm())) {
                visitRepository.save(visit);
            }
            return false;
        }

        if (lastServiceDate != null) {
            percentage.setLastServiceDate(lastServiceDate);
        }
        if (lastServiceKm != null) {
            PercentageDistance.lastKm(percentage, lastServiceKm);
        }

        Long intervalKm = percentage.getIntervalKm();
        Integer intervalMonth = percentage.getIntervalMonth();

        Integer nextServiceKm = resolveNextServiceKm(line.getNextServiceMileage(), lastServiceKm, intervalKm);
        if (nextServiceKm != null) {
            PercentageDistance.nextKm(percentage, nextServiceKm);
        }

        LocalDate nextServiceDate = usableNextDate(line.getNextServiceDate(), lastServiceDate, intervalMonth);
        percentage.setNextServiceDate(nextServiceDate);
        if (nextServiceDate == null) {
            percentage.setMonthPercentage(null);
            percentage.setRemainingMonths(null);
        }

        Long carMileage = car.getMileage();
        if (lastServiceKm != null && nextServiceKm != null && carMileage != null) {
            long totalKm = nextServiceKm - lastServiceKm;
            long remainingKmRaw = nextServiceKm - carMileage;
            PercentageDistance.remainingKm(percentage, (int) Math.max(remainingKmRaw, 0));
            if (totalKm > 0) {
                int kmPct = (int) Math.round((remainingKmRaw * 100.0) / totalKm);
                percentage.setKmPercentage(Math.max(0, Math.min(100, kmPct)));
            } else {
                percentage.setKmPercentage(0);
            }
        }

        if (lastServiceDate != null && nextServiceDate != null) {
            long lastDay = lastServiceDate.toEpochDay();
            long nextDay = nextServiceDate.toEpochDay();
            long nowDay = LocalDate.now().toEpochDay();
            long totalDays = nextDay - lastDay;
            long remainingDays = Math.max(nextDay - nowDay, 0);
            if (totalDays > 0) {
                int monthPct = (int) Math.round((remainingDays * 100.0) / totalDays);
                percentage.setMonthPercentage(Math.max(0, Math.min(100, monthPct)));
            }
            percentage.setRemainingMonths(nextServiceDate);
        }

        percentage.setStatus(PercentageStatus.EDITED_BY_PARTNER.name());
        percentage.setPartnerRecordId(matchedRecordId);
        percentage.setLastPartnerSyncAt(LocalDateTime.now());
        PercentageDistance.fillMissingMiles(percentage);
        if (!Objects.equals(previousLastDate, percentage.getLastServiceDate())
                || !Objects.equals(previousLastKm, percentage.getLastServiceKm())
                || !Objects.equals(previousNextDate, percentage.getNextServiceDate())
                || !Objects.equals(previousNextKm, percentage.getNextServiceKm())) {
            reminderNoticeLedger.forgetMaintenance(percentage.getId());
        }

        log.info("Applied Hyper partner data | carId={}, serviceName={}, lastKm={}, lastDate={}, nextKm={} (hyper={}), nextDate={} (hyper={}), intervalKm={}, intervalMonth={}",
                car.getCarId(), percentage.getServiceNameEn(), lastServiceKm, lastServiceDate,
                nextServiceKm, line.getNextServiceMileage() != null,
                nextServiceDate, line.getNextServiceDate() != null,
                intervalKm, intervalMonth);
        return true;
    }

    /**
     * A next date that is not after the last service is not a time interval.
     * Month interval 0 does not invent one. A positive interval fills the date when the line has none.
     */
    private static LocalDate usableNextDate(LocalDate lineNext, LocalDate lastServiceDate, Integer intervalMonth) {
        LocalDate next = lineNext;
        if (lastServiceDate != null && next != null && !next.isAfter(lastServiceDate)) {
            next = null;
        }
        if (next == null && lastServiceDate != null && intervalMonth != null && intervalMonth > 0) {
            next = lastServiceDate.plusMonths(intervalMonth);
        }
        return next;
    }

    /** Line-level next km from Hyper can be invalid; fall back to template interval when needed. */
    private Integer resolveNextServiceKm(Integer lineNext, Integer lastServiceKm, Long intervalKm) {
        if (lineNext != null && lastServiceKm != null && lineNext > lastServiceKm) {
            return lineNext;
        }
        if (lastServiceKm != null && intervalKm != null && intervalKm > 0) {
            return Math.toIntExact(lastServiceKm + intervalKm);
        }
        return lineNext;
    }

    private String recordIdOf(Visit visit) {
        if (visit.getHyperRecordId() != null) {
            return String.valueOf(visit.getHyperRecordId());
        }
        // Panel ziyarəti: Hyper id yoxdur, öz id-si ilə izlənir.
        return visit.getId() != null ? "visit:" + visit.getId() : null;
    }

    /** Panel lines carry their own done date/km; Hyper lines fall back to the visit. */
    private static LocalDate doneDate(HyperServiceMatch match) {
        LocalDate lineDate = match.line().getDoneDate();
        return lineDate != null ? lineDate : match.visit().getLastServiceDate();
    }

    private static Integer doneKm(HyperServiceMatch match) {
        Integer lineKm = match.line().getDoneKm();
        return lineKm != null ? lineKm : match.visit().getLastServiceMileage();
    }

    private record HyperServiceMatch(Visit visit, VisitServiceLine line) {
    }
}
