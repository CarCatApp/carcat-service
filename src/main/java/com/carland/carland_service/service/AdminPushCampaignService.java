package com.carland.carland_service.service;

import com.carland.carland_service.digitalhistory.DigitalHistoryLang;
import com.carland.carland_service.dto.request.AdminPushAudienceRequest;
import com.carland.carland_service.dto.request.AdminPushSendRequest;
import com.carland.carland_service.dto.response.AdminPushCampaignView;
import com.carland.carland_service.dto.response.AdminPushExcelParseResponse;
import com.carland.carland_service.dto.response.AdminPushFiltersResponse;
import com.carland.carland_service.dto.response.AdminPushPreviewResponse;
import com.carland.carland_service.dto.response.AdminPushPreviewSample;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.web.multipart.MultipartFile;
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
import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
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
    private final ObjectMapper objectMapper;

    public AdminPushCampaignService(
            DeviceTokenRepository deviceTokenRepository,
            CustomerRepository customerRepository,
            CarRepository carRepository,
            EngineTypeRepository engineTypeRepository,
            PushCampaignRepository pushCampaignRepository,
            @Lazy PushCampaignWorker pushCampaignWorker,
            PushPayloadTemplateService pushPayloadTemplateService,
            PushNotificationService pushNotificationService,
            ObjectMapper objectMapper
    ) {
        this.deviceTokenRepository = deviceTokenRepository;
        this.customerRepository = customerRepository;
        this.carRepository = carRepository;
        this.engineTypeRepository = engineTypeRepository;
        this.pushCampaignRepository = pushCampaignRepository;
        this.pushCampaignWorker = pushCampaignWorker;
        this.pushPayloadTemplateService = pushPayloadTemplateService;
        this.pushNotificationService = pushNotificationService;
        this.objectMapper = objectMapper;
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
            Map<String, String> columns = columnsOf(row);
            if (row.customer() != null && isBlank(columns.get("ad"))) {
                emptyNames++;
            }
            if (samples.size() < PREVIEW_SAMPLES && !isBlank(titleTpl)
                    && (!isBlank(bodyTpl) || !audience.excelRows().isEmpty())) {
                samples.add(AdminPushPreviewSample.builder()
                        .userId(row.deviceToken().getUserId())
                        .phone(columns.get("telefon"))
                        .name(columns.get("ad"))
                        .brand(columns.get("marka"))
                        .model(columns.get("model"))
                        .title(PushCopyFill.fill(titleTpl, columns))
                        .body(bodyOf(bodyTpl, columns, !audience.excelRows().isEmpty()))
                        .build());
            }
        }
        boolean excel = !audience.excelRows().isEmpty();
        return AdminPushPreviewResponse.builder()
                .audienceCount(audience.count())
                .accountType(audience.accountType())
                .gender(!excel && audience.phones().isEmpty() ? audience.gender() : null)
                .brand(!excel && audience.phones().isEmpty() ? audience.brandRaw() : null)
                .engineTypeId(!excel && audience.phones().isEmpty() ? audience.engineTypeId() : null)
                .engineTypeName(!excel && audience.phones().isEmpty() ? audience.engineTypeName() : null)
                .phoneNumbers(audience.phones().isEmpty() ? null : audience.phones())
                .emptyNameCount(emptyNames)
                .missingPhoneCount(phones.missing())
                .noTokenCount(phones.noToken())
                .invalidPhoneCount(audience.invalidPhoneCount())
                .duplicatePhoneCount(audience.duplicatePhoneCount())
                .excelColumns(excel ? audience.excelColumns() : null)
                .samples(samples)
                .build();
    }

    public byte[] exportExcel(AdminPushAudienceRequest request) {
        ResolvedAudience audience = resolveAudience(request == null ? new AdminPushAudienceRequest() : request);
        List<AudienceRow> rows = loadAudience(audience);
        List<PushExcelSheet.ExportRow> export = new ArrayList<>();
        for (AudienceRow row : rows) {
            Map<String, String> columns = columnsOf(row);
            export.add(new PushExcelSheet.ExportRow(
                    row.deviceToken() == null ? null : row.deviceToken().getUserId(),
                    columns.get("telefon"),
                    columns.get("ad"),
                    columns.get("soyad"),
                    columns.get("marka"),
                    columns.get("model")
            ));
        }
        return PushExcelSheet.write(export);
    }

    public AdminPushExcelParseResponse parseExcel(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidStatusException("Excel file is required");
        }
        try {
            PushExcelSheet.Parsed parsed = PushExcelSheet.parse(file.getInputStream());
            return AdminPushExcelParseResponse.builder()
                    .columns(parsed.columns())
                    .rows(parsed.rows())
                    .rowCount(parsed.rows().size())
                    .invalidPhoneCount(parsed.invalidPhoneCount())
                    .duplicatePhoneCount(parsed.duplicatePhoneCount())
                    .build();
        } catch (IOException ex) {
            throw new InvalidStatusException("Excel file could not be read");
        }
    }

    public AdminPushCampaignView queue(AdminPushSendRequest request, String actor) {
        LocalizedCopy copy = resolveCopy(request);
        ResolvedAudience audience = resolveAudience(request);
        if (audience.count() == 0) {
            throw new InvalidStatusException("No devices match these filters");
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
                .filterAccountType(audience.accountType())
                .filterGender(audience.phones().isEmpty() && !guestAudience(audience.accountType()) ? audience.gender() : null)
                .filterBrand(audience.phones().isEmpty() && !guestAudience(audience.accountType()) ? audience.brandRaw() : null)
                .filterEngineTypeId(audience.phones().isEmpty() && !guestAudience(audience.accountType()) ? audience.engineTypeId() : null)
                .filterEngineTypeName(audience.phones().isEmpty() && !guestAudience(audience.accountType()) ? audience.engineTypeName() : null)
                .filterPhones(audience.phones().isEmpty() || guestAudience(audience.accountType()) ? null : String.join("\n", audience.phones()))
                .excelRows(audience.excelRows().isEmpty() ? null : writeExcel(audience.excelRows()))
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
        AudienceRow row;
        List<Map<String, String>> excelRows = excelRowsOf(request);
        if (!excelRows.isEmpty()) {
            Map<String, String> excel = excelRowFor(excelRows, phone);
            if (excel == null) {
                throw new ResourceNotFoundException("Test phone is not in the Excel rows");
            }
            row = excelRowOf(token, customer, excel);
        } else {
            row = rowOf(token, customer, carsByUser(List.of(customer.getUserId())), null, null);
        }
        Map<String, String> columns = columnsOf(row);
        String title = PushCopyFill.fill(copy.titleAz(), columns);
        String body = bodyOf(copy.bodyAz(), columns, !excelRows.isEmpty());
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
        if (guestAudience(campaign.getFilterAccountType())) {
            return rowsOf(deviceTokenRepository.findGuestAudience(), null, null);
        }
        List<Map<String, String>> excelRows = readExcel(campaign.getExcelRows());
        if (!excelRows.isEmpty()) {
            return excelAudience(excelRows);
        }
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
        if (guestAudience(audience.accountType())) {
            return rowsOf(deviceTokenRepository.findGuestAudience(), null, null);
        }
        if (!audience.excelRows().isEmpty()) {
            return excelAudience(audience.excelRows());
        }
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
        String lang = customer != null
                ? DigitalHistoryLang.normalize(customer.getNotificationLanguage())
                : DigitalHistoryLang.normalize(token.getLanguage());
        Car car = token.getUserId() == null ? null : pickCar(cars.get(token.getUserId()), brandRaw, engineTypeId);
        return new AudienceRow(token, lang, customer, car, columnsFrom(customer, car));
    }

    static String filledTitle(PushCampaign campaign, AudienceRow row) {
        return PushCopyFill.fill(titleFor(campaign, row.lang()), columnsOf(row));
    }

    static String filledBody(PushCampaign campaign, AudienceRow row) {
        return bodyOf(bodyFor(campaign, row.lang()), columnsOf(row), excelCampaign(campaign));
    }

    static boolean personalized(PushCampaign campaign) {
        if (PushCopyFill.needsFill(
                campaign.getTitle(), campaign.getBody(),
                campaign.getTitleEn(), campaign.getBodyEn(),
                campaign.getTitleRu(), campaign.getBodyRu())) {
            return true;
        }
        return excelCampaign(campaign) && isBlank(campaign.getBody());
    }

    static boolean excelCampaign(PushCampaign campaign) {
        return campaign != null && campaign.getExcelRows() != null && !campaign.getExcelRows().isBlank();
    }

    static String bodyOf(String template, Map<String, String> columns, boolean excel) {
        if (excel && isBlank(template)) {
            return PushExcelSheet.joinAfterPhone(columns);
        }
        return PushCopyFill.fill(template, columns);
    }

    static Map<String, String> columnsOf(AudienceRow row) {
        if (row.columns() != null && !row.columns().isEmpty()) {
            return row.columns();
        }
        return columnsFrom(row.customer(), row.car());
    }

    static Map<String, String> columnsFrom(Customer customer, Car car) {
        Map<String, String> columns = new LinkedHashMap<>();
        columns.put("ad", customer == null ? "" : nullToEmpty(customer.getName()));
        columns.put("soyad", customer == null ? "" : nullToEmpty(customer.getSurname()));
        columns.put("marka", car == null ? "" : nullToEmpty(car.getBrand()));
        columns.put("model", car == null ? "" : nullToEmpty(car.getModel()));
        columns.put("telefon", customer == null ? "" : nullToEmpty(customer.getPhoneNumber()));
        return columns;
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
        String accountType = accountTypeOf(request == null ? null : request.getAccountType());
        if (guestAudience(accountType)) {
            int count = (int) deviceTokenRepository.countGuestAudience();
            return new ResolvedAudience(
                    count, accountType, null, null, null, null, List.of(), List.of(), List.of(), 0, 0);
        }
        List<Map<String, String>> excelRows = excelRowsOf(request);
        if (!excelRows.isEmpty()) {
            List<String> phones = excelRows.stream()
                    .map(row -> row.get("telefon"))
                    .filter(phone -> phone != null && !phone.isBlank())
                    .toList();
            int count = (int) deviceTokenRepository.countAudienceByPhones(phoneLookupKeys(phones));
            return new ResolvedAudience(
                    count, accountType, null, null, null, null, phones, excelRows, excelColumnsOf(excelRows), 0, 0);
        }
        List<String> phones = normalizePhones(request == null ? null : request.getPhoneNumbers());
        if (!phones.isEmpty()) {
            int count = (int) deviceTokenRepository.countAudienceByPhones(phoneLookupKeys(phones));
            return new ResolvedAudience(count, accountType, null, null, null, null, phones, List.of(), List.of(), 0, 0);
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
        return new ResolvedAudience(count, accountType, gender, brandRaw, engineTypeId, engineTypeName, List.of(), List.of(), List.of(), 0, 0);
    }

    static String accountTypeOf(String raw) {
        if (raw == null || raw.isBlank()) {
            return "USER";
        }
        String value = raw.trim().toUpperCase(Locale.ROOT);
        if ("GUEST".equals(value) || "UNREGISTERED".equals(value)) {
            return "GUEST";
        }
        return "USER";
    }

    static boolean guestAudience(String accountType) {
        return "GUEST".equals(accountTypeOf(accountType));
    }

    private LocalizedCopy resolveCopy(AdminPushSendRequest request) {
        if (request == null) {
            throw new MissingFieldException("Title and body are required");
        }
        String titleAz = firstNonBlank(request.getTitleAz(), request.getTitle());
        String bodyAz = firstNonBlank(request.getBodyAz(), request.getBody());
        boolean excel = request.getExcelRows() != null && !request.getExcelRows().isEmpty();
        if (isBlank(titleAz) || (isBlank(bodyAz) && !excel)) {
            throw new MissingFieldException("Title and body (az) are required");
        }
        titleAz = titleAz.trim();
        bodyAz = isBlank(bodyAz) ? "" : bodyAz.trim();
        String titleEn = blankToNull(request.getTitleEn());
        String bodyEn = blankToNull(request.getBodyEn());
        String titleRu = blankToNull(request.getTitleRu());
        String bodyRu = blankToNull(request.getBodyRu());
        validateLen("az title", titleAz, TITLE_MAX);
        if (!bodyAz.isEmpty()) {
            validateLen("az body", bodyAz, BODY_MAX);
        }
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
                .accountType(accountTypeOf(c.getFilterAccountType()))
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
        boolean placeholders = PushCopyFill.needsFill(copy.titleAz(), copy.bodyAz(), copy.titleEn(), copy.bodyEn(),
                copy.titleRu(), copy.bodyRu());
        boolean concat = isBlank(copy.bodyAz());
        if (!placeholders && !concat) {
            return;
        }
        for (AudienceRow row : rows) {
            Map<String, String> columns = columnsOf(row);
            validateLen("filled title", PushCopyFill.fill(titleForCopy(copy, row.lang()), columns), TITLE_MAX);
            validateLen("filled body", bodyOf(bodyForCopy(copy, row.lang()), columns, concat), BODY_MAX);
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

    record AudienceRow(
            DeviceToken deviceToken,
            String lang,
            Customer customer,
            Car car,
            Map<String, String> columns
    ) {
    }

    private record PhoneGap(int missing, int noToken) {
    }

    private record ResolvedAudience(
            int count,
            String accountType,
            String gender,
            String brandRaw,
            Long engineTypeId,
            String engineTypeName,
            List<String> phones,
            List<Map<String, String>> excelRows,
            List<String> excelColumns,
            int invalidPhoneCount,
            int duplicatePhoneCount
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

    private List<Map<String, String>> excelRowsOf(AdminPushAudienceRequest request) {
        if (request == null || request.getExcelRows() == null || request.getExcelRows().isEmpty()) {
            return List.of();
        }
        return PushExcelSheet.canonicalize(request.getExcelRows());
    }

    private List<AudienceRow> excelAudience(List<Map<String, String>> excelRows) {
        List<AudienceRow> rows = new ArrayList<>();
        for (Map<String, String> excel : excelRows) {
            Customer customer = findCustomerByPhone(excel.get("telefon"));
            if (customer == null) {
                continue;
            }
            DeviceToken token = deviceTokenRepository.findByUserId(customer.getUserId());
            if (token == null || isBlank(token.getDeviceToken())) {
                continue;
            }
            rows.add(excelRowOf(token, customer, excel));
        }
        return rows;
    }

    private AudienceRow excelRowOf(DeviceToken token, Customer customer, Map<String, String> excel) {
        String lang = customer == null ? "az" : DigitalHistoryLang.normalize(customer.getNotificationLanguage());
        return new AudienceRow(token, lang, customer, null, excel);
    }

    private static Map<String, String> excelRowFor(List<Map<String, String>> excelRows, String phone) {
        for (Map<String, String> row : excelRows) {
            if (phone.equals(row.get("telefon"))) {
                return row;
            }
        }
        return null;
    }

    private static List<String> excelColumnsOf(List<Map<String, String>> rows) {
        LinkedHashSet<String> columns = new LinkedHashSet<>();
        for (Map<String, String> row : rows) {
            columns.addAll(row.keySet());
        }
        return List.copyOf(columns);
    }

    private String writeExcel(List<Map<String, String>> rows) {
        try {
            return objectMapper.writeValueAsString(rows);
        } catch (JsonProcessingException ex) {
            throw new InvalidStatusException("Excel rows could not be stored");
        }
    }

    private List<Map<String, String>> readExcel(String stored) {
        if (stored == null || stored.isBlank()) {
            return List.of();
        }
        try {
            List<LinkedHashMap<String, String>> storedRows = objectMapper.readValue(
                    stored, new TypeReference<List<LinkedHashMap<String, String>>>() {
                    });
            return PushExcelSheet.canonicalize(new ArrayList<>(storedRows));
        } catch (JsonProcessingException ex) {
            throw new InvalidStatusException("Stored Excel rows could not be read");
        }
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
