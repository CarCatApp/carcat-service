package com.carland.carland_service.service;

import com.carland.carland_service.service.VisitHistoryService;
import com.carland.carland_service.service.CarService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

/**
 * After add-car: Hyper history first, then one forced percentage execute.
 *
 * <p>Decoupled from addCar, async, best-effort. Hyper down/slow never blocks addCar.</p>
 *
 * tr: Araç ekleme sonrası: önce Hyper, sonra zorunlu (force) yüzde execute.
 * en: After add-car: Hyper first, then forced percentage execute.
 */
@Service
@Slf4j
public class AfterAddCarSyncService {

    private final CarService carService;
    private final VisitHistoryService visitHistoryService;

    public AfterAddCarSyncService(@Lazy CarService carService,
                                  VisitHistoryService visitHistoryService) {
        this.carService = carService;
        this.visitHistoryService = visitHistoryService;
    }

    /**
     * tr: Araç ekleme sonrası asenkron: önce Hyper geçmişi, sonra tek yüzde hesaplama.
     *     Mobil PUT aynı araca kısa süre içinde gelirse execute cooldown ile atlanır.
     * en: After add-car async: Hyper history first, then one percentage recompute.
     *     A mobile PUT for the same car within the cooldown is skipped.
     */
    @Async
    public void syncAfterAddCar(Long carId,
                                String vin,
                                String phoneNumber,
                                String userIdHeader,
                                String timezone,
                                String acceptLanguage) {
        log.info("[pct-status-debug] afterAddCar async START | carId={}, vin={}, thread={}",
                carId, vin, Thread.currentThread().getName());

        // 1) Hyper first so execute sees partner visits (one compute, not empty then again).
        try {
            log.info("[pct-status-debug] afterAddCar calling Hyper sync (async) | carId={}, vin={}", carId, vin);
            visitHistoryService.getServiceHistoryByVin(vin, phoneNumber, userIdHeader, acceptLanguage);
            log.info("[pct-status-debug] afterAddCar Hyper sync finished (async) | carId={}, vin={}", carId, vin);
        } catch (Exception e) {
            log.warn("[pct-status-debug] afterAddCar Hyper sync failed | carId={}, vin={}, reason={}",
                    carId, vin, e.getMessage());
        }

        // 2) Recompute percentages once with whatever Hyper wrote (best-effort).
        try {
            log.info("[pct-status-debug] afterAddCar calling executeServicePercentages (async) | carId={}", carId);
            carService.executeServicePercentages(carId, phoneNumber, userIdHeader, timezone, acceptLanguage, true);
            log.info("[pct-status-debug] afterAddCar executeServicePercentages finished (async) | carId={}", carId);
        } catch (Exception e) {
            log.warn("[pct-status-debug] afterAddCar executeServicePercentages failed | carId={}, reason={}", carId, e.getMessage());
        }

        log.info("[pct-status-debug] afterAddCar async END | carId={}, vin={}", carId, vin);
    }
}
