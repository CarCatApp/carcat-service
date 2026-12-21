package com.carland.carland_service.service;

import com.carland.carland_service.deeplink.DeepLinkContract;
import com.carland.carland_service.entity.Car;
import com.carland.carland_service.entity.Customer;
import com.carland.carland_service.entity.DeviceToken;
import com.carland.carland_service.entity.Notification;
import com.carland.carland_service.entity.Percentage;
import com.carland.carland_service.entity.ReminderNoticeSend;
import com.carland.carland_service.entity.ReminderNoticeSettings;
import com.carland.carland_service.reminder.ReminderNoticeAudience;
import com.carland.carland_service.reminder.ReminderNoticePlan;
import com.carland.carland_service.reminder.ReminderNoticeText;
import com.carland.carland_service.repository.CarRepository;
import com.carland.carland_service.repository.DeviceTokenRepository;
import com.carland.carland_service.repository.NotificationRepository;
import com.carland.carland_service.repository.PercentageRepository;
import com.carland.carland_service.repository.ReminderNoticeSendRepository;
import com.carland.carland_service.util.PlateNumbers;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * tr: Üç xatırlatma. Testdə yalnız user 53, 54, 55, 92, 93. Düymə bağlıdırsa həmin iş susur.
 *     Token yoxdursa push və siyahı yazılmır. CREATED faiz sətirinə baxım push-u getmir.
 *     Plaka hər push-da düşür. Turun sonunda haqqı çatan, tokeni olan və tokensiz sayılır.
 * en: Three reminders. The test run reaches only users 53, 54, 55, 92 and 93. A closed switch stays silent.
 *     No token means no push and no list row. A CREATED percentage gets no maintenance push.
 *     Every push carries the plate. The run counts who qualified, who has a token, and who does not.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReminderNoticeJobService {

    private static final ZoneId BAKU = ZoneId.of("Asia/Baku");
    private static final long MILEAGE_ROW = 0L;

    private final Object lock = new Object();

    private final ReminderNoticeService reminderNoticeService;
    private final ReminderNoticeSendRepository sendRepository;
    private final CarRepository carRepository;
    private final PercentageRepository percentageRepository;
    private final DeviceTokenRepository deviceTokenRepository;
    private final NotificationRepository notificationRepository;
    private final PushNotificationService pushNotificationService;

    @Value("${carland.reminder-notices.mock-only:true}")
    private boolean mockOnly;

    public void mileage() {
        synchronized (lock) {
            ReminderNoticeSettings settings = reminderNoticeService.load();
            if (!settings.isMileageEnabled()) {
                return;
            }
            Tally tally = new Tally();
            for (Car car : cars()) {
                LocalDateTime anchor = mileageAnchor(car);
                int period = ReminderNoticePlan.mileagePeriod(
                        anchor, LocalDateTime.now(BAKU), settings.getMileageIntervalDays());
                if (period < 1) {
                    continue;
                }
                String cycle = mileageCycle(anchor, period);
                if (already(car.getCarId(), MILEAGE_ROW, ReminderNoticeSend.KIND_MILEAGE, cycle)) {
                    continue;
                }
                String lang = language(car.getCustomer());
                String title = ReminderNoticeText.fill(title(settings, ReminderNoticeSend.KIND_MILEAGE, lang), "", carLabel(car), plateLabel(car));
                String body = ReminderNoticeText.fillBody(body(settings, ReminderNoticeSend.KIND_MILEAGE, lang), "", carLabel(car), plateLabel(car));
                Delivery delivery = deliver(car, title, body, DeepLinkContract.TYPE_MILEAGE_UPDATE,
                        DeepLinkContract.SCREEN_MILEAGE_UPDATE, null);
                if (delivery == Delivery.SENT) {
                    mark(car.getCarId(), MILEAGE_ROW, ReminderNoticeSend.KIND_MILEAGE, cycle,
                            ReminderNoticeSend.STATUS_SENT);
                }
                tally.add(delivery);
            }
            log.info("reminder mileage finished {}", tally);
        }
    }

    public void soon() {
        synchronized (lock) {
            ReminderNoticeSettings settings = reminderNoticeService.load();
            if (!settings.isSoonEnabled()) {
                return;
            }
            Tally tally = new Tally();
            for (Hit hit : hits()) {
                ReminderNoticePlan.Action action = ReminderNoticePlan.maintenance(
                        hit.shown(), settings.getSoonPercent(), settings.getDuePercent(), true, settings.isDueEnabled());
                if (action != ReminderNoticePlan.Action.SOON) {
                    continue;
                }
                if (already(hit.car().getCarId(), hit.percentage().getId(), ReminderNoticeSend.KIND_SOON, hit.cycle())) {
                    continue;
                }
                tally.add(sendMaintenance(hit, ReminderNoticeSend.KIND_SOON, settings,
                        DeepLinkContract.TYPE_MAINTENANCE_DUE_SOON));
            }
            log.info("reminder soon finished {}", tally);
        }
    }

    public void due() {
        synchronized (lock) {
            ReminderNoticeSettings settings = reminderNoticeService.load();
            if (!settings.isDueEnabled()) {
                return;
            }
            Tally tally = new Tally();
            for (Hit hit : hits()) {
                ReminderNoticePlan.Action action = ReminderNoticePlan.maintenance(
                        hit.shown(), settings.getSoonPercent(), settings.getDuePercent(), false, true);
                if (action != ReminderNoticePlan.Action.DUE) {
                    continue;
                }
                if (already(hit.car().getCarId(), hit.percentage().getId(), ReminderNoticeSend.KIND_DUE, hit.cycle())) {
                    continue;
                }
                tally.add(sendMaintenance(hit, ReminderNoticeSend.KIND_DUE, settings,
                        DeepLinkContract.TYPE_MAINTENANCE_DUE));
            }
            log.info("reminder due finished {}", tally);
        }
    }

    private Delivery sendMaintenance(Hit hit, String kind, ReminderNoticeSettings settings, String type) {
        String lang = language(hit.car().getCustomer());
        String part = partName(hit.percentage(), lang);
        String title = ReminderNoticeText.fill(title(settings, kind, lang), part, carLabel(hit.car()), plateLabel(hit.car()));
        String body = ReminderNoticeText.fillBody(body(settings, kind, lang), part, carLabel(hit.car()), plateLabel(hit.car()));
        String item = hit.percentage().getServiceId() == null ? part : Long.toString(hit.percentage().getServiceId());
        Delivery delivery = deliver(hit.car(), title, body, type, DeepLinkContract.SCREEN_CAR_SERVICES, item);
        if (delivery == Delivery.SENT) {
            mark(hit.car().getCarId(), hit.percentage().getId(), kind, hit.cycle(), ReminderNoticeSend.STATUS_SENT);
        }
        return delivery;
    }

    private Delivery deliver(Car car, String title, String body, String type, String screen, String itemCode) {
        Customer customer = car.getCustomer();
        if (customer == null || customer.getUserId() == null) {
            log.info("reminder skipped, no device token carId={} type={}", car.getCarId(), type);
            return Delivery.NO_TOKEN;
        }
        DeviceToken token = deviceTokenRepository.findByUserId(customer.getUserId());
        if (token == null || token.getDeviceToken() == null || token.getDeviceToken().isBlank()) {
            log.info("reminder skipped, no device token userId={} carId={} type={}",
                    customer.getUserId(), car.getCarId(), type);
            return Delivery.NO_TOKEN;
        }
        Map<String, String> data = new LinkedHashMap<>();
        data.put("v", DeepLinkContract.V1);
        data.put("screen", screen);
        data.put("type", type);
        data.put("carId", Long.toString(car.getCarId()));
        if (itemCode != null && !itemCode.isBlank()) {
            data.put("itemCode", itemCode);
        }
        try {
            pushNotificationService.send(title, body, token.getDeviceToken().trim(), data);
        } catch (RuntimeException ex) {
            log.warn("reminder push failed userId={} carId={} type={} error={}",
                    customer.getUserId(), car.getCarId(), type, ex.getClass().getSimpleName());
            return Delivery.FAILED;
        }
        notificationRepository.save(Notification.builder()
                .createdAt(Notification.nowLocal())
                .customerId(customer.getUserId())
                .title(title)
                .notificationText(body)
                .type(type)
                .status("ACTIVE")
                .isRead(false)
                .contractVersion(DeepLinkContract.V1)
                .screen(screen)
                .carId(Long.toString(car.getCarId()))
                .itemCode(itemCode)
                .build());
        return Delivery.SENT;
    }

    private List<Hit> hits() {
        List<Car> cars = cars();
        if (cars.isEmpty()) {
            return List.of();
        }
        Map<Long, Car> byId = new HashMap<>();
        List<Long> ids = new ArrayList<>();
        for (Car car : cars) {
            if (car.getCarId() == null) {
                continue;
            }
            byId.put(car.getCarId(), car);
            ids.add(car.getCarId());
        }
        if (ids.isEmpty()) {
            return List.of();
        }
        List<Hit> hits = new ArrayList<>();
        for (Percentage percentage : percentageRepository.findActiveByCarIdIn(ids)) {
            Car car = byId.get(percentage.getCarId());
            if (car == null) {
                continue;
            }
            if (!ReminderNoticePlan.maintenanceAllowed(percentage.getStatus())) {
                continue;
            }
            Integer shown = shown(percentage, car);
            String cycle = cycle(percentage);
            if (shown == null || cycle == null) {
                continue;
            }
            hits.add(new Hit(car, percentage, shown, cycle));
        }
        return hits;
    }

    private List<Car> cars() {
        if (!mockOnly) {
            log.warn("reminder audience is everyone; mock-only is off");
            return carRepository.findAllWithCustomer();
        }
        List<Long> userIds = ReminderNoticeAudience.USER_IDS;
        log.info("reminder mock audience users={}", userIds);
        return carRepository.findWithCustomerByUserIds(userIds);
    }

    private static LocalDateTime mileageAnchor(Car car) {
        LocalDateTime updated = car.getLastMileageUpdateAt();
        return updated != null ? updated : car.getCreatedAt();
    }

    private static String mileageCycle(LocalDateTime anchor, int period) {
        return anchor + "|" + period;
    }

    private static Integer shown(Percentage percentage, Car car) {
        return ReminderNoticePlan.shown(
                percentage.getLastServiceKm(),
                percentage.getNextServiceKm(),
                car.getMileage(),
                percentage.getLastServiceDate(),
                percentage.getNextServiceDate(),
                java.time.LocalDate.now(BAKU));
    }

    private static String cycle(Percentage percentage) {
        if (percentage.getLastServiceDate() == null && percentage.getLastServiceKm() == null) {
            return null;
        }
        return String.valueOf(percentage.getLastServiceDate()) + "|" + percentage.getLastServiceKm();
    }

    private boolean already(Long carId, Long percentageId, String kind, String cycle) {
        return sendRepository.existsByCarIdAndPercentageIdAndKindAndCycleKeyAndStatus(
                carId, percentageId, kind, cycle, ReminderNoticeSend.STATUS_SENT);
    }

    private void mark(Long carId, Long percentageId, String kind, String cycle, String status) {
        try {
            sendRepository.save(ReminderNoticeSend.builder()
                    .carId(carId)
                    .percentageId(percentageId)
                    .kind(kind)
                    .cycleKey(cycle)
                    .status(status)
                    .createdAt(LocalDateTime.now(BAKU))
                    .build());
        } catch (DataIntegrityViolationException ex) {
            log.info("reminder mark already stored carId={} kind={}", carId, kind);
        }
    }

    private static String language(Customer customer) {
        String lang = customer == null ? null : BookingMineService.langOf(customer.getNotificationLanguage());
        if ("en".equals(lang) || "ru".equals(lang)) {
            return lang;
        }
        return "az";
    }

    private static String title(ReminderNoticeSettings settings, String kind, String lang) {
        return switch (kind) {
            case ReminderNoticeSend.KIND_DUE -> switch (lang) {
                case "en" -> settings.getDueTitleEn();
                case "ru" -> settings.getDueTitleRu();
                default -> settings.getDueTitleAz();
            };
            case ReminderNoticeSend.KIND_MILEAGE -> switch (lang) {
                case "en" -> settings.getMileageTitleEn();
                case "ru" -> settings.getMileageTitleRu();
                default -> settings.getMileageTitleAz();
            };
            default -> switch (lang) {
                case "en" -> settings.getSoonTitleEn();
                case "ru" -> settings.getSoonTitleRu();
                default -> settings.getSoonTitleAz();
            };
        };
    }

    private static String body(ReminderNoticeSettings settings, String kind, String lang) {
        return switch (kind) {
            case ReminderNoticeSend.KIND_DUE -> switch (lang) {
                case "en" -> settings.getDueBodyEn();
                case "ru" -> settings.getDueBodyRu();
                default -> settings.getDueBodyAz();
            };
            case ReminderNoticeSend.KIND_MILEAGE -> switch (lang) {
                case "en" -> settings.getMileageBodyEn();
                case "ru" -> settings.getMileageBodyRu();
                default -> settings.getMileageBodyAz();
            };
            default -> switch (lang) {
                case "en" -> settings.getSoonBodyEn();
                case "ru" -> settings.getSoonBodyRu();
                default -> settings.getSoonBodyAz();
            };
        };
    }

    private static String partName(Percentage percentage, String lang) {
        String name = switch (lang) {
            case "en" -> percentage.getServiceNameEn();
            case "ru" -> percentage.getServiceNameRu();
            default -> percentage.getServiceNameAz();
        };
        if (name == null || name.isBlank()) {
            name = percentage.getServiceName();
        }
        return name == null ? "" : name.trim();
    }

    private static String carLabel(Car car) {
        String brand = car.getBrand() == null ? "" : car.getBrand().trim();
        String model = car.getModel() == null ? "" : car.getModel().trim();
        String label = (brand + " " + model).trim();
        if (!label.isEmpty()) {
            return label;
        }
        return plateLabel(car);
    }

    private static String plateLabel(Car car) {
        String formatted = PlateNumbers.format(car.getPlateNumber());
        if (formatted == null || formatted.isBlank()) {
            return "";
        }
        return formatted.trim();
    }

    private record Hit(Car car, Percentage percentage, Integer shown, String cycle) {
    }

    private enum Delivery {
        NO_TOKEN,
        FAILED,
        SENT
    }

    private static final class Tally {
        private int eligible;
        private int withToken;
        private int withoutToken;
        private int sent;

        private void add(Delivery delivery) {
            eligible++;
            if (delivery == Delivery.NO_TOKEN) {
                withoutToken++;
                return;
            }
            withToken++;
            if (delivery == Delivery.SENT) {
                sent++;
            }
        }

        @Override
        public String toString() {
            return "eligible=" + eligible
                    + " withToken=" + withToken
                    + " withoutToken=" + withoutToken
                    + " sent=" + sent;
        }
    }
}
