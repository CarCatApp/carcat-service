package com.carland.carland_service.service;

import com.carland.carland_service.digitalhistory.DigitalHistoryLang;
import com.carland.carland_service.dto.request.AdminPushAudienceRequest;
import com.carland.carland_service.dto.request.AdminPushSendRequest;
import com.carland.carland_service.dto.response.AdminPushCampaignView;
import com.carland.carland_service.dto.response.AdminPushFiltersResponse;
import com.carland.carland_service.dto.response.AdminPushPreviewResponse;
import com.carland.carland_service.dto.response.AdminPushPreviewSample;
import com.carland.carland_service.entity.Car;
import com.carland.carland_service.entity.Customer;
import com.carland.carland_service.entity.DeviceToken;
import com.carland.carland_service.entity.EngineType;
import com.carland.carland_service.entity.PushCampaign;
import com.carland.carland_service.exceptions.InvalidStatusException;
import com.carland.carland_service.exceptions.MissingFieldException;
import com.carland.carland_service.exceptions.ResourceNotFoundException;
import com.carland.carland_service.repository.CarRepository;
import com.carland.carland_service.repository.CustomerRepository;
import com.carland.carland_service.repository.DeviceTokenRepository;
import com.carland.carland_service.repository.EngineTypeRepository;
import com.carland.carland_service.repository.PushCampaignRepository;
import com.carland.carland_service.util.GenderNormalizer;
import com.carland.carland_service.util.PhoneNumbers;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * tr: Admin push kampanyası: telefon listesi veya AND kitle, az zorunlu çok dilli metin, kuyruk.
 * en: Admin push campaign: phone list or AND audience, az-required multilingual copy, queue.
 */
@Service
public class AdminPushCampaignService {

    private static final int TITLE_MAX = 100;
    private static final int BODY_MAX = 300;
    /** Count cap. The column is text, so the list is not cut by a character limit. */
    private static final int PHONE_MAX = 10_000;
    private static final int PREVIEW_SAMPLES = 5;
    private static final ZoneId BAKU = ZoneId.of("Asia/Baku");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");

    private final PushNotificationService pushNotificationService;

    private final DeviceTokenRepository deviceTokenRepository;
    private final CustomerRepository customerRepository;
    private final CarRepository carRepository;
    private final EngineTypeRepository engineTypeRepository;
    private final PushCampaignRepository pushCampaignRepository;
    private final PushCampaignWorker pushCampaignWorker;
    private final PushPayloadTemplateService pushPayloadTemplateService;

    public AdminPushCampaignService(
            DeviceTokenRepository deviceTokenRepository,
            CustomerRepository customerRepository,
            CarRepository carRepository,
            EngineTypeRepository engineTypeRepository,
            PushCampaignRepository pushCampaignRepository,
            @Lazy PushCampaignWorker pushCampaignWorker,
            PushPayloadTemplateService pushPayloadTemplateService,
            PushNotificationService pushNotificationService
    ) {
        this.deviceTokenRepository = deviceTokenRepository;
        this.customerRepository = customerRepository;
        this.carRepository = carRepository;
        this.engineTypeRepository = engineTypeRepository;
        this.pushCampaignRepository = pushCampaignRepository;
        this.pushCampaignWorker = pushCampaignWorker;
        this.pushPayloadTemplateService = pushPayloadTemplateService;
        this.pushNotificationService = pushNotificationService;
    }

    public AdminPushFiltersResponse filters() {
        List<AdminPushFiltersResponse.EngineTypeOption> engines = engineTypeRepository
                .findAllByStatusOrderByEngineTypeIdAsc("ACTIVE")
                .stream()
                .map(et -> AdminPushFiltersResponse.EngineTypeOption.builder()
                        .id(et.getEngineTypeId())
                        .name(et.getEngineType())
                        .build())
                .toList();
        return AdminPushFiltersResponse.builder()
                .genders(List.of("MALE", "FEMALE"))
                .brands(carRepository.findDistinctBrands())
                .engineTypes(engines)
                .build();
    }

    public AdminPushPreviewResponse preview(AdminPushAudienceRequest request) {
        return preview(request, null);
    }

    public AdminPushPreviewResponse preview(AdminPushAudienceRequest request, AdminPushSendRequest copy) {
        ResolvedAudience audience = resolveAudience(request);
        List<AudienceRow> rows = loadAudience(audience);
        PhoneGap phones = phoneGaps(audience.phones());
        int emptyNames = 0;
        List<AdminPushPreviewSample> samples = new ArrayList<>();
        String titleTpl = copy == null ? null : firstNonBlank(copy.getTitleAz(), copy.getTitle());
        String bodyTpl = copy == null ? null : firstNonBlank(copy.getBodyAz(), copy.getBody());
        for (AudienceRow row : rows) {
            if (row.customer() == null || isBlank(row.customer().getName())) {
                emptyNames++;
            }
            if (samples.size() < PREVIEW_SAMPLES && !isBlank(titleTpl) && !isBlank(bodyTpl)) {
                PushCopyFill.Values values = valuesOf(row);
                samples.add(AdminPushPreviewSample.builder()
                        .userId(row.deviceToken().getUserId())
                        .phone(row.customer() == null ? null : row.customer().getPhoneNumber())
                        .name(row.customer() == null ? null : row.customer().getName())
                        .brand(values.brand())
                        .model(values.model())
                        .title(PushCopyFill.fill(titleTpl, values))
                        .body(PushCopyFill.fill(bodyTpl, values))
                        .build());
            }
        }
        return AdminPushPreviewResponse.builder()
                .audienceCount(audience.count())
                .gender(audience.phones().isEmpty() ? audience.gender() : null)
                .brand(audience.phones().isEmpty() ? audience.brandRaw() : null)
                .engineTypeId(audience.phones().isEmpty() ? audience.engineTypeId() : null)
                .engineTypeName(audience.phones().isEmpty() ? audience.engineTypeName() : null)
                .phoneNumbers(audience.phones().isEmpty() ? null : audience.phones())
                .emptyNameCount(emptyNames)
                .missingPhoneCount(phones.missing())
                .noTokenCount(phones.noToken())
                .samples(samples)
                .build();
    }

    public AdminPushCampaignView queue(AdminPushSendRequest request, String actor) {
        LocalizedCopy copy = resolveCopy(request);
        ResolvedAudience audience = resolveAudience(request);
        if (audience.count() == 0) {
            throw new InvalidStatusException("No users with a device token match these filters");
        }
        requireFilledFits(copy, loadAudience(audience));
        LocalDateTime scheduledAt = parseSchedule(request);
        boolean later = scheduledAt != null;
        PushCampaign campaign = PushCampaign.builder()
                .title(copy.titleAz())
                .body(copy.bodyAz())
                .titleEn(copy.titleEn())
                .bodyEn(copy.bodyEn())
                .titleRu(copy.titleRu())
                .bodyRu(copy.bodyRu())
                .filterGender(audience.phones().isEmpty() ? audience.gender() : null)
                .filterBrand(audience.phones().isEmpty() ? audience.brandRaw() : null)
                .filterEngineTypeId(audience.phones().isEmpty() ? audience.engineTypeId() : null)
                .filterEngineTypeName(audience.phones().isEmpty() ? audience.engineTypeName() : null)
                .filterPhones(audience.phones().isEmpty() ? null : String.join("\n", audience.phones()))
                .status(later ? PushCampaign.SCHEDULED : PushCampaign.QUEUED)
                .audienceCount(audience.count())
                .successCount(0)
                .failedCount(0)
                .createdBy(actor)
                .createdAt(LocalDateTime.now(BAKU))
                .scheduledAt(scheduledAt)
                .build();
        pushPayloadTemplateService.attach(campaign, request.getPayloadId(), request.getPromoCode());
        campaign = pushCampaignRepository.save(campaign);
        pushCampaignRepository.flush();
        if (!later) {
            pushCampaignWorker.run(campaign.getId());
        }
        return toView(campaign);
    }

    public Map<String, String> testSend(AdminPushSendRequest request) {
        LocalizedCopy copy = resolveCopy(request);
        String phone = PhoneNumbers.normalize(request == null ? null : request.getTestPhone());
        if (phone == null) {
            throw new MissingFieldException("testPhone");
        }
        Customer customer = findCustomerByPhone(phone);
        if (customer == null) {
            throw new ResourceNotFoundException("Customer not found");
        }
        DeviceToken token = deviceTokenRepository.findByUserId(customer.getUserId());
        if (token == null || isBlank(token.getDeviceToken())) {
            throw new InvalidStatusException("No device token for this phone");
        }
        AudienceRow row = rowOf(token, customer, carsByUser(List.of(customer.getUserId())), null, null);
        PushCopyFill.Values values = valuesOf(row);
        String title = PushCopyFill.fill(copy.titleAz(), values);
        String body = PushCopyFill.fill(copy.bodyAz(), values);
        validateLen("filled az title", title, TITLE_MAX);
        validateLen("filled az body", body, BODY_MAX);
        pushNotificationService.send(title, body, token.getDeviceToken());
        return Map.of("title", title, "body", body, "phone", phone);
    }

    public void releaseDue() {
        LocalDateTime now = LocalDateTime.now(BAKU);
        for (PushCampaign campaign : pushCampaignRepository.findByStatusAndScheduledAtLessThanEqual(
                PushCampaign.SCHEDULED, now)) {
            campaign.setStatus(PushCampaign.QUEUED);
            pushCampaignRepository.save(campaign);
            pushCampaignWorker.run(campaign.getId());
        }
    }

    public AdminPushCampaignView get(Long id) {
        PushCampaign campaign = pushCampaignRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Campaign not found"));
        return toView(campaign);
    }

    public List<AdminPushCampaignView> recent() {
        return pushCampaignRepository.findAll(
                        PageRequest.of(0, 15, Sort.by(Sort.Direction.DESC, "createdAt")))
                .getContent()
                .stream()
                .map(this::toView)
                .toList();
    }

    List<AudienceRow> loadAudience(PushCampaign campaign) {
        List<DeviceToken> tokens;
        List<String> phones = parseStoredPhones(campaign.getFilterPhones());
        String brandRaw = campaign.getFilterBrand();
        Long engineTypeId = campaign.getFilterEngineTypeId();
        if (!phones.isEmpty()) {
            tokens = deviceTokenRepository.findAudienceByPhones(phoneLookupKeys(phones));
            brandRaw = null;
            engineTypeId = null;
        } else {
            String brand = campaign.getFilterBrand() == null
                    ? null
                    : campaign.getFilterBrand().trim().toLowerCase(Locale.ROOT);
            String engineName = campaign.getFilterEngineTypeName() == null
                    ? null
                    : campaign.getFilterEngineTypeName().trim().toLowerCase(Locale.ROOT);
            tokens = deviceTokenRepository.findAudience(
                    campaign.getFilterGender(),
                    brand,
                    campaign.getFilterEngineTypeId(),
                    engineName
            );
        }
        return rowsOf(tokens, brandRaw, engineTypeId);
    }

    private List<AudienceRow> loadAudience(ResolvedAudience audience) {
        List<DeviceToken> tokens;
        if (!audience.phones().isEmpty()) {
            tokens = deviceTokenRepository.findAudienceByPhones(phoneLookupKeys(audience.phones()));
            return rowsOf(tokens, null, null);
        }
        String brand = audience.brandRaw() == null ? null : audience.brandRaw().trim().toLowerCase(Locale.ROOT);
        tokens = deviceTokenRepository.findAudience(
                audience.gender(), brand, audience.engineTypeId(), audience.engineTypeName());
        return rowsOf(tokens, audience.brandRaw(), audience.engineTypeId());
    }

    private List<AudienceRow> rowsOf(List<DeviceToken> tokens, String brandRaw, Long engineTypeId) {
        if (tokens == null || tokens.isEmpty()) {
            return List.of();
        }
        Set<Long> userIds = tokens.stream()
                .map(DeviceToken::getUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<Long, Customer> customers = customerRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(Customer::getUserId, c -> c, (a, b) -> a));
        Map<Long, List<Car>> cars = carsByUser(userIds);
        List<AudienceRow> rows = new ArrayList<>(tokens.size());
        for (DeviceToken token : tokens) {
            rows.add(rowOf(token, customers.get(token.getUserId()), cars, brandRaw, engineTypeId));
        }
        return rows;
    }

    private AudienceRow rowOf(DeviceToken token, Customer customer, Map<Long, List<Car>> cars,
                              String brandRaw, Long engineTypeId) {
        String lang = customer == null ? "az" : DigitalHistoryLang.normalize(customer.getNotificationLanguage());
        Car car = pickCar(cars.get(token.getUserId()), brandRaw, engineTypeId);
        return new AudienceRow(token, lang, customer, car);
    }

    static String filledTitle(PushCampaign campaign, AudienceRow row) {
        return PushCopyFill.fill(titleFor(campaign, row.lang()), valuesOf(row));
    }

    static String filledBody(PushCampaign campaign, AudienceRow row) {
        return PushCopyFill.fill(bodyFor(campaign, row.lang()), valuesOf(row));
    }

    static boolean personalized(PushCampaign campaign) {
        return PushCopyFill.needsFill(
                campaign.getTitle(), campaign.getBody(),
                campaign.getTitleEn(), campaign.getBodyEn(),
                campaign.getTitleRu(), campaign.getBodyRu());
    }

    static PushCopyFill.Values valuesOf(AudienceRow row) {
        Customer customer = row.customer();
        Car car = row.car();
        return new PushCopyFill.Values(
                customer == null ? null : customer.getName(),
                customer == null ? null : customer.getSurname(),
                car == null ? null : car.getBrand(),
                car == null ? null : car.getModel(),
                customer == null ? null : customer.getPhoneNumber()
        );
    }

    static String titleFor(PushCampaign campaign, String lang) {
        return pickText(lang, campaign.getTitleEn(), campaign.getTitleRu(), campaign.getTitle());
    }

    static String bodyFor(PushCampaign campaign, String lang) {
        return pickText(lang, campaign.getBodyEn(), campaign.getBodyRu(), campaign.getBody());
    }

    private static String pickText(String lang, String en, String ru, String az) {
        String code = DigitalHistoryLang.normalize(lang);
        if ("en".equals(code) && !isBlank(en)) {
            return en.trim();
        }
        if ("ru".equals(code) && !isBlank(ru)) {
            return ru.trim();
        }
        return az == null ? "" : az.trim();
    }

    private ResolvedAudience resolveAudience(AdminPushAudienceRequest request) {
        List<String> phones = normalizePhones(request == null ? null : request.getPhoneNumbers());
        if (!phones.isEmpty()) {
            int count = (int) deviceTokenRepository.countAudienceByPhones(phoneLookupKeys(phones));
            return new ResolvedAudience(count, null, null, null, null, phones);
        }
        String gender = request == null ? null : GenderNormalizer.filterOrNull(request.getGender());
        String brandRaw = request == null ? null : blankToNull(request.getBrand());
        String brand = brandRaw == null ? null : brandRaw.toLowerCase(Locale.ROOT);
        Long engineTypeId = request == null ? null : request.getEngineTypeId();
        String engineTypeName = null;
        if (engineTypeId != null) {
            EngineType et = engineTypeRepository.findByEngineTypeId(engineTypeId);
            if (et == null) {
                throw new IllegalArgumentException("Unknown engine type");
            }
            if (et.getEngineType() != null && !et.getEngineType().isBlank()) {
                engineTypeName = et.getEngineType().trim().toLowerCase(Locale.ROOT);
            }
        }
        int count = (int) deviceTokenRepository.countAudience(gender, brand, engineTypeId, engineTypeName);
        return new ResolvedAudience(count, gender, brandRaw, engineTypeId, engineTypeName, List.of());
    }

    private LocalizedCopy resolveCopy(AdminPushSendRequest request) {
        if (request == null) {
            throw new MissingFieldException("Title and body are required");
        }
        String titleAz = firstNonBlank(request.getTitleAz(), request.getTitle());
        String bodyAz = firstNonBlank(request.getBodyAz(), request.getBody());
        if (isBlank(titleAz) || isBlank(bodyAz)) {
            throw new MissingFieldException("Title and body (az) are required");
        }
        titleAz = titleAz.trim();
        bodyAz = bodyAz.trim();
        String titleEn = blankToNull(request.getTitleEn());
        String bodyEn = blankToNull(request.getBodyEn());
        String titleRu = blankToNull(request.getTitleRu());
        String bodyRu = blankToNull(request.getBodyRu());
        validateLen("az title", titleAz, TITLE_MAX);
        validateLen("az body", bodyAz, BODY_MAX);
        if (titleEn != null) {
            validateLen("en title", titleEn, TITLE_MAX);
        }
        if (bodyEn != null) {
            validateLen("en body", bodyEn, BODY_MAX);
        }
        if (titleRu != null) {
            validateLen("ru title", titleRu, TITLE_MAX);
        }
        if (bodyRu != null) {
            validateLen("ru body", bodyRu, BODY_MAX);
        }
        return new LocalizedCopy(titleAz, bodyAz, titleEn, bodyEn, titleRu, bodyRu);
    }

    private static void validateLen(String label, String value, int max) {
        if (value.length() > max) {
            throw new InvalidStatusException(label + " must be " + max + " characters or fewer");
        }
    }

    private List<String> normalizePhones(List<String> raw) {
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<String> out = new LinkedHashSet<>();
        for (String entry : raw) {
            if (entry == null || entry.isBlank()) {
                continue;
            }
            for (String part : entry.split("[,;\\n\\r]+")) {
                if (part == null || part.isBlank()) {
                    continue;
                }
                String normalized = PhoneNumbers.normalize(part.trim());
                if (normalized == null) {
                    throw new IllegalArgumentException("Invalid phone number: " + part.trim());
                }
                out.add(normalized);
                if (out.size() > PHONE_MAX) {
                    throw new InvalidStatusException("At most " + PHONE_MAX + " phone numbers allowed");
                }
            }
        }
        return List.copyOf(out);
    }

    private static List<String> phoneLookupKeys(List<String> normalized) {
        LinkedHashSet<String> keys = new LinkedHashSet<>();
        for (String phone : normalized) {
            keys.add(phone);
            if (phone.startsWith("+")) {
                keys.add(phone.substring(1));
            } else {
                keys.add("+" + phone);
            }
        }
        return List.copyOf(keys);
    }

    private static List<String> parseStoredPhones(String stored) {
        if (stored == null || stored.isBlank()) {
            return List.of();
        }
        LinkedHashSet<String> out = new LinkedHashSet<>();
        for (String line : stored.split("\\R")) {
            String normalized = PhoneNumbers.normalize(line);
            if (normalized != null) {
                out.add(normalized);
            }
        }
        return List.copyOf(out);
    }

    private AdminPushCampaignView toView(PushCampaign c) {
        List<String> phones = parseStoredPhones(c.getFilterPhones());
        return AdminPushCampaignView.builder()
                .id(c.getId())
                .title(c.getTitle())
                .body(c.getBody())
                .titleEn(c.getTitleEn())
                .bodyEn(c.getBodyEn())
                .titleRu(c.getTitleRu())
                .bodyRu(c.getBodyRu())
                .status(c.getStatus())
                .audienceCount(c.getAudienceCount() == null ? 0 : c.getAudienceCount())
                .successCount(c.getSuccessCount() == null ? 0 : c.getSuccessCount())
                .failedCount(c.getFailedCount() == null ? 0 : c.getFailedCount())
                .gender(c.getFilterGender())
                .brand(c.getFilterBrand())
                .engineTypeId(c.getFilterEngineTypeId())
                .engineTypeName(c.getFilterEngineTypeName())
                .phoneNumbers(phones.isEmpty() ? null : phones)
                .createdBy(c.getCreatedBy())
                .errorMessage(c.getErrorMessage())
                .createdAt(c.getCreatedAt())
                .startedAt(c.getStartedAt())
                .finishedAt(c.getFinishedAt())
                .scheduledAt(c.getScheduledAt())
                .build();
    }

    private void requireFilledFits(LocalizedCopy copy, List<AudienceRow> rows) {
        if (!PushCopyFill.needsFill(copy.titleAz(), copy.bodyAz(), copy.titleEn(), copy.bodyEn(),
                copy.titleRu(), copy.bodyRu())) {
            return;
        }
        for (AudienceRow row : rows) {
            PushCopyFill.Values values = valuesOf(row);
            validateLen("filled title", PushCopyFill.fill(titleForCopy(copy, row.lang()), values), TITLE_MAX);
            validateLen("filled body", PushCopyFill.fill(bodyForCopy(copy, row.lang()), values), BODY_MAX);
        }
    }

    private static String titleForCopy(LocalizedCopy copy, String lang) {
        return pickText(lang, copy.titleEn(), copy.titleRu(), copy.titleAz());
    }

    private static String bodyForCopy(LocalizedCopy copy, String lang) {
        return pickText(lang, copy.bodyEn(), copy.bodyRu(), copy.bodyAz());
    }

    private LocalDateTime parseSchedule(AdminPushSendRequest request) {
        if (request == null) {
            return null;
        }
        String day = blankToNull(request.getScheduledDate());
        String clock = blankToNull(request.getScheduledTime());
        if (day == null && clock == null) {
            return null;
        }
        if (day == null || clock == null) {
            throw new MissingFieldException("scheduledDate and scheduledTime");
        }
        try {
            LocalDateTime at = LocalDateTime.of(LocalDate.parse(day, DAY), LocalTime.parse(clock, CLOCK));
            if (!at.isAfter(LocalDateTime.now(BAKU))) {
                throw new InvalidStatusException("Scheduled time must be in the future");
            }
            return at;
        } catch (DateTimeParseException ex) {
            throw new InvalidStatusException("Schedule must be yyyy-MM-dd and HH:mm");
        }
    }

    private PhoneGap phoneGaps(List<String> phones) {
        if (phones == null || phones.isEmpty()) {
            return new PhoneGap(0, 0);
        }
        int missing = 0;
        int noToken = 0;
        for (String phone : phones) {
            Customer customer = findCustomerByPhone(phone);
            if (customer == null) {
                missing++;
                continue;
            }
            DeviceToken token = deviceTokenRepository.findByUserId(customer.getUserId());
            if (token == null || isBlank(token.getDeviceToken())) {
                noToken++;
            }
        }
        return new PhoneGap(missing, noToken);
    }

    private Customer findCustomerByPhone(String phone) {
        Customer customer = customerRepository.findByPhoneNumber(phone);
        if (customer != null) {
            return customer;
        }
        if (phone != null && phone.startsWith("+")) {
            return customerRepository.findByPhoneNumber(phone.substring(1));
        }
        return phone == null ? null : customerRepository.findByPhoneNumber("+" + phone);
    }

    private Map<Long, List<Car>> carsByUser(Iterable<Long> userIds) {
        List<Long> ids = new ArrayList<>();
        for (Long id : userIds) {
            if (id != null) {
                ids.add(id);
            }
        }
        Map<Long, List<Car>> map = new HashMap<>();
        if (ids.isEmpty()) {
            return map;
        }
        for (Car car : carRepository.findWithCustomerByUserIds(ids)) {
            if (car.getCustomer() == null || car.getCustomer().getUserId() == null) {
                continue;
            }
            map.computeIfAbsent(car.getCustomer().getUserId(), ignored -> new ArrayList<>()).add(car);
        }
        for (List<Car> cars : map.values()) {
            cars.sort((left, right) -> {
                if (left.getCreatedAt() == null && right.getCreatedAt() == null) {
                    return Long.compare(idOf(right), idOf(left));
                }
                if (left.getCreatedAt() == null) {
                    return 1;
                }
                if (right.getCreatedAt() == null) {
                    return -1;
                }
                return right.getCreatedAt().compareTo(left.getCreatedAt());
            });
        }
        return map;
    }

    private static long idOf(Car car) {
        return car.getCarId() == null ? 0L : car.getCarId();
    }

    private static Car pickCar(List<Car> cars, String brandRaw, Long engineTypeId) {
        if (cars == null || cars.isEmpty()) {
            return null;
        }
        String brand = brandRaw == null ? null : brandRaw.trim().toLowerCase(Locale.ROOT);
        for (Car car : cars) {
            if (brand != null && (car.getBrand() == null || !brand.equals(car.getBrand().trim().toLowerCase(Locale.ROOT)))) {
                continue;
            }
            if (engineTypeId != null && !engineTypeId.equals(car.getEngineTypeId())) {
                continue;
            }
            return car;
        }
        return cars.get(0);
    }

    private static String firstNonBlank(String primary, String fallback) {
        if (!isBlank(primary)) {
            return primary.trim();
        }
        if (!isBlank(fallback)) {
            return fallback.trim();
        }
        return null;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    record AudienceRow(DeviceToken deviceToken, String lang, Customer customer, Car car) {
    }

    private record PhoneGap(int missing, int noToken) {
    }

    private record ResolvedAudience(
            int count,
            String gender,
            String brandRaw,
            Long engineTypeId,
            String engineTypeName,
            List<String> phones
    ) {
    }

    private record LocalizedCopy(
            String titleAz,
            String bodyAz,
            String titleEn,
            String bodyEn,
            String titleRu,
            String bodyRu
    ) {
    }
}
