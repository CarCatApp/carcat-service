package com.carland.carland_service.service;

import com.carland.carland_service.dto.booking.BookingActor;
import com.carland.carland_service.dto.booking.BookingCancelRequest;
import com.carland.carland_service.dto.booking.BookingCancelReasonView;
import com.carland.carland_service.dto.booking.BookingCancelReasonsResponse;
import com.carland.carland_service.dto.booking.BookingCanceledReasonView;
import com.carland.carland_service.dto.booking.BookingCarView;
import com.carland.carland_service.dto.booking.BookingDetailResponse;
import com.carland.carland_service.dto.booking.BookingInspectionView;
import com.carland.carland_service.dto.booking.BookingLineView;
import com.carland.carland_service.dto.booking.BookingMineResponse;
import com.carland.carland_service.dto.booking.BookingPackageView;
import com.carland.carland_service.dto.booking.BookingPatchRequest;
import com.carland.carland_service.dto.booking.BookingServiceLineView;
import com.carland.carland_service.dto.booking.BookingView;
import com.carland.carland_service.entity.Booking;
import com.carland.carland_service.entity.BookingCancelReason;
import com.carland.carland_service.entity.BookingFeedback;
import com.carland.carland_service.entity.BookingIndividualLine;
import com.carland.carland_service.entity.BookingInspection;
import com.carland.carland_service.entity.BookingItem;
import com.carland.carland_service.entity.BookingSelectedService;
import com.carland.carland_service.entity.Branch;
import com.carland.carland_service.entity.Calendar;
import com.carland.carland_service.entity.Car;
import com.carland.carland_service.entity.Customer;
import com.carland.carland_service.entity.Partner;
import com.carland.carland_service.entity.Range;
import com.carland.carland_service.enums.BookingMode;
import com.carland.carland_service.enums.BookingStatus;
import com.carland.carland_service.exceptions.ConflictException;
import com.carland.carland_service.exceptions.ForbiddenException;
import com.carland.carland_service.exceptions.MissingFieldException;
import com.carland.carland_service.exceptions.ResourceNotFoundException;
import com.carland.carland_service.repository.BookingCancelReasonRepository;
import com.carland.carland_service.repository.BookingFeedbackRepository;
import com.carland.carland_service.repository.BookingIndividualLineRepository;
import com.carland.carland_service.repository.BookingInspectionRepository;
import com.carland.carland_service.repository.BookingItemRepository;
import com.carland.carland_service.repository.BookingMessageRepository;
import com.carland.carland_service.repository.BookingRepository;
import com.carland.carland_service.repository.BookingSelectedServiceRepository;
import com.carland.carland_service.repository.CarRepository;
import com.carland.carland_service.repository.PartnerPhotoRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * tr: Owner rezervasyon listesi + detay + iptal (CRCT-285).
 * unreadCount: şubenin gönderdiği ve müşterinin POST /read ile seen yapmadığı mesajlar.
 * purpose boş veya recently: her şubenin son rezervasyonu. all: bütün kayıtlar, en yeni önce.
 * en: Owner booking list + detail + cancel (CRCT-285).
 * unreadCount: branch messages the customer has not marked seen with POST /read.
 * purpose blank or recently: latest booking per branch. all: every booking, newest first.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BookingMineService {

    static final String DEFAULT_TZ = "Asia/Baku";
    static final String PURPOSE_RECENTLY = "recently";
    static final String PURPOSE_ALL = "all";
    static final String PAST_OR_COMPLETED = "Cannot cancel a completed or past booking";
    static final int CANCEL_TEXT_MAX = 500;
    static final String LOGO_PATH = "/api/v1/photo/for/partner/get/";
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter STARTS = DateTimeFormatter.ISO_OFFSET_DATE_TIME;

    private final BookingRepository bookingRepository;
    private final BookingItemRepository bookingItemRepository;
    private final BookingSelectedServiceRepository bookingSelectedServiceRepository;
    private final BookingIndividualLineRepository individualLineRepository;
    private final BookingInspectionRepository inspectionRepository;
    private final CarRepository carRepository;
    private final BookingCreateService bookingCreateService;
    private final BookingCancelReasonRepository cancelReasonRepository;
    private final PartnerPhotoRepository partnerPhotoRepository;
    private final ObjectMapper objectMapper;
    private final StaffBookingLiveService staffBookingLiveService;
    private final BookingPushService bookingPushService;
    private final BookingMessageRepository bookingMessageRepository;
    private final BookingFeedbackRepository bookingFeedbackRepository;
    private final BookingAuditService bookingAuditService;

    @Transactional(readOnly = true)
    public BookingMineResponse mine(Long customerUserId, String statusCsv, Long carId,
                                    Integer page, Integer pageSize, Integer limit, String timezoneHeader) {
        return mine(customerUserId, statusCsv, carId, page, pageSize, limit, timezoneHeader, null);
    }

    @Transactional(readOnly = true)
    public BookingMineResponse mine(Long customerUserId, String statusCsv, Long carId,
                                    Integer page, Integer pageSize, Integer limit, String timezoneHeader,
                                    String acceptLanguage) {
        return mine(customerUserId, statusCsv, carId, page, pageSize, limit, timezoneHeader, acceptLanguage, null);
    }

    @Transactional(readOnly = true)
    public BookingMineResponse mine(Long customerUserId, String statusCsv, Long carId,
                                    Integer page, Integer pageSize, Integer limit, String timezoneHeader,
                                    String acceptLanguage, String purpose) {
        if (customerUserId == null) {
            throw MissingFieldException.required("X-User-Id");
        }
        String wanted = purposeOf(purpose);
        requireOwnedCar(customerUserId, carId);
        String timezone = timezoneHeader == null || timezoneHeader.isBlank() ? DEFAULT_TZ : timezoneHeader.trim();
        int safePage = page == null || page < 1 ? 1 : page;
        int size = limit != null ? limit : (pageSize == null ? 20 : pageSize);
        if (size < 1) {
            size = 20;
        }
        size = Math.min(size, 50);
        Pageable pageable = PageRequest.of(safePage - 1, size);
        List<String> statuses = parseStatuses(statusCsv);
        Page<Long> ids = PURPOSE_ALL.equals(wanted)
                ? allIds(customerUserId, carId, statuses, pageable)
                : latestIds(customerUserId, carId, statuses, pageable);
        return toMineResponse(ids, countsOf(customerUserId, carId), safePage, size, timezone, acceptLanguage);
    }

    @Transactional(readOnly = true)
    public BookingMineResponse listByCarIds(Collection<Long> carIds, String statusCsv,
                                            Integer page, Integer pageSize, String acceptLanguage) {
        int safePage = page == null || page < 0 ? 0 : page;
        int size = pageSize == null || pageSize < 1 ? 20 : Math.min(pageSize, 50);
        if (carIds == null || carIds.isEmpty()) {
            return emptyMine(safePage, size);
        }
        Pageable pageable = PageRequest.of(safePage, size);
        List<String> statuses = parseStatuses(statusCsv);
        Page<Long> ids = statuses.isEmpty()
                ? bookingRepository.findAllIdsByCarIdIn(carIds, pageable)
                : bookingRepository.findAllIdsByCarIdInAndStatusIn(carIds, statuses, pageable);
        return toMineResponse(ids, countsOfCarIds(carIds), safePage, size, DEFAULT_TZ, acceptLanguage);
    }

    @Transactional(readOnly = true)
    public BookingDetailResponse detail(Long customerUserId, String bookingKey, String timezoneHeader) {
        return detail(customerUserId, bookingKey, timezoneHeader, null);
    }

    @Transactional(readOnly = true)
    public BookingDetailResponse detail(Long customerUserId, String bookingKey, String timezoneHeader,
                                        String acceptLanguage) {
        if (customerUserId == null) {
            throw MissingFieldException.required("X-User-Id");
        }
        if (bookingKey == null || bookingKey.isBlank()) {
            throw MissingFieldException.required("bookingId");
        }
        String timezone = timezoneHeader == null || timezoneHeader.isBlank() ? DEFAULT_TZ : timezoneHeader.trim();
        Booking booking = loadOwned(customerUserId, bookingKey.trim());
        return toDetail(booking, timezone, acceptLanguage);
    }

    @Transactional(readOnly = true)
    public BookingDetailResponse detailByCarIds(Collection<Long> carIds, String bookingKey, String acceptLanguage) {
        if (bookingKey == null || bookingKey.isBlank()) {
            throw MissingFieldException.required("bookingId");
        }
        Booking booking = loadByKey(bookingKey.trim());
        if (booking.getCarId() == null || carIds == null || !carIds.contains(booking.getCarId())) {
            throw new ResourceNotFoundException("booking not found");
        }
        return toDetail(booking, DEFAULT_TZ, acceptLanguage);
    }

    private BookingDetailResponse toDetail(Booking booking, String timezone, String acceptLanguage) {
        List<BookingItem> rows = booking.getId() == null
                ? List.of()
                : bookingItemRepository.findByBooking_IdOrderByIdAsc(booking.getId());
        List<BookingLineView> lines = new ArrayList<>();
        for (BookingItem row : rows) {
            lines.add(BookingLineView.builder()
                    .serviceKey(row.getServiceKey())
                    .title(row.getTitleSnapshot())
                    .priceMin(row.getPriceMin())
                    .priceMax(row.getPriceMax())
                    .build());
        }
        Range range = booking.getRange();
        Calendar calendar = range == null ? null : range.getCalendar();
        Branch branch = booking.getBranch();
        Partner partner = branch == null ? null : branch.getPartner();
        String mode = range == null || range.getBookingMode() == null || range.getBookingMode().isBlank()
                ? BookingMode.INSTANT.apiValue() : range.getBookingMode();
        List<BookingServiceLineView> individualServices = individualLines(booking, acceptLanguage);
        BookingInspectionView inspection = inspectionOf(booking);
        BookingFeedback feedback = booking.getId() == null
                ? null
                : bookingFeedbackRepository.findByBookingId(booking.getId()).orElse(null);
        return BookingDetailResponse.builder()
                .bookingId(booking.getId())
                .ref(booking.getRef())
                .status(booking.getStatus())
                .bookingMode(mode)
                .branchId(branch == null ? null : branch.getId())
                .branchName(branch == null ? null : branch.getName())
                .branchAddress(branch == null ? null : branch.getAddress())
                .lat(branch == null ? null : branch.getLat())
                .lng(branch == null ? null : branch.getLng())
                .partnerId(partner == null ? null : partner.getId())
                .partnerName(partner == null ? null : partner.getName())
                .logoUrl(logoUrl(partner))
                .slotId(range == null ? null : range.getRangeId())
                .day(calendar == null || calendar.getDay() == null ? null : calendar.getDay().toString())
                .start(clock(range == null ? null : range.getStart(), timezone))
                .end(clock(range == null ? null : range.getEnd(), timezone))
                .startsAt(startsAt(range == null ? null : range.getStart(), timezone))
                .timezone(timezone)
                .car(carOf(booking))
                .bookedPackage(packageOf(booking))
                .services(servicesOf(booking, acceptLanguage))
                .individualServices(individualServices)
                .inspection(inspection)
                .serviceLabel(BookingSelectionViews.label(
                        booking.getPackageName(),
                        !individualServices.isEmpty(),
                        !lines.isEmpty(),
                        inspection != null))
                .items(lines)
                .priceMin(booking.getPriceMin())
                .priceMax(booking.getPriceMax())
                .currency(booking.getCurrency() == null ? "AZN" : booking.getCurrency())
                .unit(BookingCreateService.UNIT)
                .unreadCount(unreadOf(booking.getId()))
                .canceledBy(canceledBy(booking.getStatus()))
                .canceledReason(canceledReasonOf(booking, acceptLanguage))
                .feedbackReacted(booking.getFeedbackReacted())
                .bookingFeedbackId(feedback == null ? null : feedback.getId())
                .feedbackVisibility(feedback == null ? null : feedback.getVisibilityStatus())
                .build();
    }

    @Transactional(readOnly = true)
    public BookingCancelReasonsResponse cancelReasons() {
        return cancelReasons(null);
    }

    @Transactional(readOnly = true)
    public BookingCancelReasonsResponse cancelReasons(String acceptLanguage) {
        String lang = langOf(acceptLanguage);
        List<BookingCancelReasonView> items = new ArrayList<>();
        for (BookingCancelReason row : cancelReasonRepository.findByActiveTrueOrderBySortOrderAscIdAsc()) {
            items.add(BookingCancelReasonView.builder()
                    .id(row.getId())
                    .title(catalogText(titles(row.getTitleJson()), lang))
                    .build());
        }
        return BookingCancelReasonsResponse.builder().items(items).build();
    }

    public BookingDetailResponse patch(Long customerUserId, String bookingKey, BookingPatchRequest request,
                                       String timezoneHeader) {
        return patch(customerUserId, bookingKey, request, timezoneHeader, null);
    }

    @Transactional
    public BookingDetailResponse patch(Long customerUserId, String bookingKey, BookingPatchRequest request,
                                       String timezoneHeader, String acceptLanguage) {
        if (customerUserId == null) {
            throw MissingFieldException.required("X-User-Id");
        }
        if (bookingKey == null || bookingKey.isBlank()) {
            throw MissingFieldException.required("bookingId");
        }
        Booking booking = loadOwned(customerUserId, bookingKey.trim());
        String status = booking.getStatus() == null ? "" : booking.getStatus().toLowerCase();
        if (BookingStatus.COMPLETED.apiValue().equals(status)) {
            throw new ConflictException("Completed bookings cannot be edited");
        }
        if (!BookingStatus.PENDING.apiValue().equals(status)
                && !BookingStatus.CONFIRMED.apiValue().equals(status)
                && !BookingStatus.AUTO_ACCEPTED.apiValue().equals(status)) {
            throw new ConflictException("booking cannot be edited");
        }
        Long slotId = request == null ? null : request.getSlotId();
        List<String> keys = request == null ? null : request.getServiceKeys();
        boolean hasKeys = keys != null && !BookingCreateService.normalizeKeys(keys).isEmpty();
        if (slotId == null && !hasKeys) {
            throw MissingFieldException.required("slotId or serviceKeys");
        }
        bookingCreateService.applyEdit(booking, slotId, hasKeys ? keys : null);
        return detail(customerUserId, String.valueOf(booking.getId()), timezoneHeader, acceptLanguage);
    }

    public BookingDetailResponse cancel(Long customerUserId, String bookingKey, BookingCancelRequest request,
                                        String timezoneHeader) {
        return cancel(customerUserId, bookingKey, request, timezoneHeader, null);
    }

    @Transactional
    public BookingDetailResponse cancel(Long customerUserId, String bookingKey, BookingCancelRequest request,
                                        String timezoneHeader, String acceptLanguage) {
        if (customerUserId == null) {
            throw MissingFieldException.required("X-User-Id");
        }
        if (bookingKey == null || bookingKey.isBlank()) {
            throw MissingFieldException.required("bookingId");
        }
        Booking booking = loadOwned(customerUserId, bookingKey.trim());
        String status = booking.getStatus() == null ? "" : booking.getStatus().toLowerCase();
        if (BookingStatus.COMPLETED.apiValue().equals(status)) {
            throw new ConflictException(PAST_OR_COMPLETED);
        }
        if (!BookingStatus.PENDING.apiValue().equals(status)
                && !BookingStatus.CONFIRMED.apiValue().equals(status)
                && !BookingStatus.AUTO_ACCEPTED.apiValue().equals(status)) {
            throw new ConflictException("booking cannot be cancelled");
        }
        Range range = booking.getRange();
        OffsetDateTime start = range == null ? null : range.getStart();
        if (start == null || !start.isAfter(OffsetDateTime.now())) {
            throw new ConflictException(PAST_OR_COMPLETED);
        }
        Long reasonId = request == null ? null : request.getReasonId();
        String typed = request == null || request.getReason() == null ? "" : request.getReason().trim();
        boolean picked = reasonId != null;
        boolean written = !typed.isEmpty();
        if (picked && written) {
            throw new ConflictException("Send either reasonId or reason");
        }
        if (!picked && !written) {
            throw MissingFieldException.required("reasonId or reason");
        }
        String code = null;
        String note;
        if (picked) {
            BookingCancelReason reason = cancelReasonRepository.findById(reasonId)
                    .filter(row -> Boolean.TRUE.equals(row.getActive()))
                    .orElseThrow(() -> new ResourceNotFoundException("cancel reason not found"));
            code = reason.getCode();
            note = catalogText(titles(reason.getTitleJson()), langOf(acceptLanguage));
        } else {
            if (typed.length() > CANCEL_TEXT_MAX) {
                throw new ConflictException("reason is too long");
            }
            note = typed;
        }
        booking.setStatus(BookingStatus.CANCELLED.apiValue());
        booking.setCancelReasonCode(code);
        booking.setCancelNote(note);
        bookingAuditService.recordStatus(booking, status, booking.getStatus(),
                BookingActor.customer(customerUserId), note);
        notifyCancelled(booking, status);
        Branch ownerBranch = booking.getBranch();
        staffBookingLiveService.refreshAfterCommit(
                ownerBranch == null ? null : ownerBranch.getId(), booking.getId());
        return detail(customerUserId, String.valueOf(booking.getId()), timezoneHeader, acceptLanguage);
    }

    private void notifyCancelled(Booking booking, String statusBefore) {
        try {
            bookingPushService.cancelled(booking, statusBefore);
        } catch (Exception ex) {
            log.warn("booking cancel push skipped id={}", booking == null ? null : booking.getId());
        }
    }

    private void requireOwnedCar(Long customerUserId, Long carId) {
        if (carId == null) {
            return;
        }
        Car car = carRepository.findByCarId(carId);
        if (car == null) {
            throw new ResourceNotFoundException("car not found");
        }
        Customer owner = car.getCustomer();
        if (owner == null || owner.getUserId() == null || !owner.getUserId().equals(customerUserId)) {
            throw new ForbiddenException("car is not yours");
        }
    }

    private Booking loadOwned(Long customerUserId, String bookingKey) {
        Booking booking = loadByKey(bookingKey);
        if (booking.getCustomerUserId() == null || !booking.getCustomerUserId().equals(customerUserId)) {
            throw new ForbiddenException("booking is not yours");
        }
        return booking;
    }

    private Booking loadByKey(String bookingKey) {
        if (bookingKey.regionMatches(true, 0, "CC-", 0, 3)) {
            return bookingRepository.findByRef(bookingKey.toUpperCase())
                    .orElseThrow(() -> new ResourceNotFoundException("booking not found"));
        }
        Long id;
        try {
            id = Long.valueOf(bookingKey);
        } catch (NumberFormatException ex) {
            throw new ResourceNotFoundException("booking not found");
        }
        return bookingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("booking not found"));
    }

    private BookingMineResponse toMineResponse(Page<Long> ids, Map<String, Long> counts,
                                               int page, int size, String timezone, String acceptLanguage) {
        List<Booking> rows = loadInIdOrder(ids.getContent());
        Map<Long, List<String>> keys = keysByBooking(rows);
        Set<Long> withPhoto = partnerIdsWithPhoto(rows);
        Map<Long, Integer> unread = unreadByBooking(rows);
        Map<Long, BookingFeedback> feedbacks = feedbackByBooking(rows);
        List<BookingView> items = new ArrayList<>();
        for (Booking booking : rows) {
            items.add(toView(booking, keys.getOrDefault(booking.getId(), List.of()), timezone, withPhoto,
                    acceptLanguage, unread.getOrDefault(booking.getId(), 0), feedbacks.get(booking.getId())));
        }
        return BookingMineResponse.builder()
                .counts(counts)
                .page(page)
                .pageSize(size)
                .total(ids.getTotalElements())
                .items(items)
                .build();
    }

    private BookingMineResponse emptyMine(int page, int size) {
        return BookingMineResponse.builder()
                .counts(emptyCounts())
                .page(page)
                .pageSize(size)
                .total(0)
                .items(List.of())
                .build();
    }

    private BookingCarView carOf(Booking booking) {
        Car car = booking.getCarId() == null ? null : carRepository.findByCarId(booking.getCarId());
        if (car == null) {
            return BookingCarView.builder()
                    .carId(booking.getCarId())
                    .vin(booking.getVin())
                    .build();
        }
        return BookingCarView.builder()
                .carId(car.getCarId())
                .vin(car.getVin() == null ? booking.getVin() : car.getVin())
                .brand(car.getBrand())
                .model(car.getModel())
                .year(car.getModelYear())
                .build();
    }

    private Page<Long> latestIds(Long userId, Long carId, List<String> statuses, Pageable pageable) {
        boolean filterStatus = !statuses.isEmpty();
        if (carId != null && filterStatus) {
            return bookingRepository.findLatestIdPerBranchByCarIdAndStatusIn(userId, carId, statuses, pageable);
        }
        if (carId != null) {
            return bookingRepository.findLatestIdPerBranchByCarId(userId, carId, pageable);
        }
        if (filterStatus) {
            return bookingRepository.findLatestIdPerBranchByStatusIn(userId, statuses, pageable);
        }
        return bookingRepository.findLatestIdPerBranch(userId, pageable);
    }

    /**
     * tr: Boş ve recently bugünkü liste. all bütün kayıtlar. Başka değer 400.
     * en: Blank and recently keep today's list. all is every row. Anything else is 400.
     */
    static String purposeOf(String purpose) {
        if (purpose == null || purpose.isBlank()) {
            return PURPOSE_RECENTLY;
        }
        String value = purpose.trim().toLowerCase(Locale.ROOT);
        if (PURPOSE_RECENTLY.equals(value) || PURPOSE_ALL.equals(value)) {
            return value;
        }
        throw new MissingFieldException("purpose is invalid");
    }

    private Page<Long> allIds(Long userId, Long carId, List<String> statuses, Pageable pageable) {
        boolean filterStatus = !statuses.isEmpty();
        if (carId != null && filterStatus) {
            return bookingRepository.findAllIdsByCarIdAndStatusIn(userId, carId, statuses, pageable);
        }
        if (carId != null) {
            return bookingRepository.findAllIdsByCarId(userId, carId, pageable);
        }
        if (filterStatus) {
            return bookingRepository.findAllIdsByStatusIn(userId, statuses, pageable);
        }
        return bookingRepository.findAllIds(userId, pageable);
    }

    private List<Booking> loadInIdOrder(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        Map<Long, Booking> byId = new LinkedHashMap<>();
        for (Booking booking : bookingRepository.findForMineByIdIn(ids)) {
            if (booking != null && booking.getId() != null) {
                byId.put(booking.getId(), booking);
            }
        }
        List<Booking> ordered = new ArrayList<>();
        for (Long id : ids) {
            Booking booking = byId.get(id);
            if (booking != null) {
                ordered.add(booking);
            }
        }
        return ordered;
    }

    /**
     * tr: SQL findLatestIdPerBranch ile aynı kural. Şube başına createdAt en büyük, eşitlikte id en büyük.
     * Sonuç createdAt azalan, eşitlikte id azalan.
     * en: Same rule as findLatestIdPerBranch. Per branch, greatest createdAt, then greatest id.
     * Result is createdAt descending, then id descending.
     */
    static List<Booking> latestPerBranch(List<Booking> rows) {
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        Map<Long, Booking> newest = new LinkedHashMap<>();
        for (Booking row : rows) {
            Long branchId = branchIdOf(row);
            if (branchId == null) {
                continue;
            }
            Booking current = newest.get(branchId);
            if (current == null || compareNewestFirst(row, current) < 0) {
                newest.put(branchId, row);
            }
        }
        List<Booking> picked = new ArrayList<>(newest.values());
        picked.sort(BookingMineService::compareNewestFirst);
        return picked;
    }

    private static Long branchIdOf(Booking row) {
        if (row == null || row.getBranch() == null) {
            return null;
        }
        return row.getBranch().getId();
    }

    private static int compareNewestFirst(Booking left, Booking right) {
        int byTime = compareTimeDesc(left.getCreatedAt(), right.getCreatedAt());
        if (byTime != 0) {
            return byTime;
        }
        long leftId = left.getId() == null ? 0L : left.getId();
        long rightId = right.getId() == null ? 0L : right.getId();
        return Long.compare(rightId, leftId);
    }

    private static int compareTimeDesc(OffsetDateTime left, OffsetDateTime right) {
        if (left == null && right == null) {
            return 0;
        }
        if (left == null) {
            return 1;
        }
        if (right == null) {
            return -1;
        }
        return right.compareTo(left);
    }

    private Map<String, Long> countsOf(Long userId, Long carId) {
        List<Object[]> rows = carId == null
                ? bookingRepository.countGroupByStatus(userId)
                : bookingRepository.countGroupByStatusAndCarId(userId, carId);
        return fillCounts(rows);
    }

    private Map<String, Long> countsOfCarIds(Collection<Long> carIds) {
        return fillCounts(bookingRepository.countGroupByStatusAndCarIdIn(carIds));
    }

    private Map<String, Long> emptyCounts() {
        return fillCounts(List.of());
    }

    private Map<String, Long> fillCounts(List<Object[]> rows) {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (BookingStatus status : BookingStatus.values()) {
            counts.put(status.apiValue(), 0L);
        }
        if (rows == null) {
            return counts;
        }
        for (Object[] row : rows) {
            if (row == null || row.length < 2 || row[0] == null) {
                continue;
            }
            String status = String.valueOf(row[0]);
            long n = row[1] instanceof Number number ? number.longValue() : 0L;
            counts.put(status, n);
        }
        return counts;
    }

    static List<String> parseStatuses(String statusCsv) {
        if (statusCsv == null || statusCsv.isBlank()) {
            return List.of();
        }
        Set<String> wanted = new LinkedHashSet<>();
        for (String raw : statusCsv.split(",")) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            String value = raw.trim().toLowerCase();
            if ("canceled".equals(value)) {
                value = BookingStatus.CANCELLED.apiValue();
            }
            wanted.add(value);
        }
        if (wanted.contains(BookingStatus.CONFIRMED.apiValue())) {
            wanted.add(BookingStatus.AUTO_ACCEPTED.apiValue());
            wanted.add(BookingStatus.PROCESSING.apiValue());
        }
        return List.copyOf(wanted);
    }

    private Map<Long, List<String>> keysByBooking(List<Booking> rows) {
        List<Long> ids = rows.stream().map(Booking::getId).toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return bookingItemRepository.findByBooking_IdIn(ids).stream()
                .collect(Collectors.groupingBy(
                        item -> item.getBooking().getId(),
                        Collectors.mapping(BookingItem::getServiceKey, Collectors.toList())
                ));
    }

    private Map<Long, Integer> unreadByBooking(List<Booking> rows) {
        List<Long> ids = new ArrayList<>();
        for (Booking booking : rows) {
            if (booking.getId() != null) {
                ids.add(booking.getId());
            }
        }
        if (ids.isEmpty()) {
            return Map.of();
        }
        List<Object[]> counts = bookingMessageRepository.countBranchUnreadByBookingId(ids);
        if (counts == null || counts.isEmpty()) {
            return Map.of();
        }
        Map<Long, Integer> out = new LinkedHashMap<>();
        for (Object[] row : counts) {
            if (row == null || row.length < 2 || !(row[0] instanceof Number) || !(row[1] instanceof Number)) {
                continue;
            }
            long id = ((Number) row[0]).longValue();
            long total = ((Number) row[1]).longValue();
            out.put(id, asCount(total));
        }
        return out;
    }

    private int unreadOf(Long bookingId) {
        if (bookingId == null) {
            return 0;
        }
        return asCount(bookingMessageRepository.countBranchUnread(bookingId));
    }

    private static int asCount(long total) {
        if (total < 0) {
            return 0;
        }
        return total > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) total;
    }

    private Map<Long, BookingFeedback> feedbackByBooking(List<Booking> rows) {
        List<Long> ids = rows.stream().map(Booking::getId).filter(id -> id != null).toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, BookingFeedback> out = new java.util.HashMap<>();
        for (BookingFeedback row : bookingFeedbackRepository.findByBookingIdIn(ids)) {
            if (row.getBookingId() != null) {
                out.put(row.getBookingId(), row);
            }
        }
        return out;
    }

    private BookingView toView(Booking booking, List<String> keys, String timezone, Set<Long> withPhoto,
                               String acceptLanguage, int unreadCount, BookingFeedback feedback) {
        Range range = booking.getRange();
        Calendar calendar = range == null ? null : range.getCalendar();
        Branch branch = booking.getBranch();
        Partner partner = branch == null ? null : branch.getPartner();
        String mode = range == null || range.getBookingMode() == null || range.getBookingMode().isBlank()
                ? BookingMode.INSTANT.apiValue() : range.getBookingMode();
        return BookingView.builder()
                .bookingId(booking.getId())
                .ref(booking.getRef())
                .status(booking.getStatus())
                .bookingMode(mode)
                .branchId(branch == null ? null : branch.getId())
                .partnerId(partner == null ? null : partner.getId())
                .branchName(branch == null ? null : branch.getName())
                .branchAddress(branch == null ? null : branch.getAddress())
                .partnerName(partner == null ? null : partner.getName())
                .logoUrl(logoUrl(partner, withPhoto))
                .slotId(range == null ? null : range.getRangeId())
                .day(calendar == null || calendar.getDay() == null ? null : calendar.getDay().toString())
                .start(clock(range == null ? null : range.getStart(), timezone))
                .end(clock(range == null ? null : range.getEnd(), timezone))
                .startsAt(startsAt(range == null ? null : range.getStart(), timezone))
                .timezone(timezone)
                .vin(booking.getVin())
                .carId(booking.getCarId())
                .serviceKeys(keys)
                .priceMin(booking.getPriceMin())
                .priceMax(booking.getPriceMax())
                .currency(booking.getCurrency() == null ? "AZN" : booking.getCurrency())
                .promoCode(booking.getPromoCode())
                .discountType(booking.getDiscountType())
                .discountValue(booking.getDiscountValue())
                .unit(BookingCreateService.UNIT)
                .unreadCount(unreadCount)
                .canceledReason(canceledReasonOf(booking, acceptLanguage))
                .feedbackReacted(booking.getFeedbackReacted())
                .bookingFeedbackId(feedback == null ? null : feedback.getId())
                .feedbackVisibility(feedback == null ? null : feedback.getVisibilityStatus())
                .build();
    }

    private BookingPackageView packageOf(Booking booking) {
        if (booking.getPackageName() == null && booking.getPackagePrice() == null) {
            return null;
        }
        Integer price = booking.getPackagePrice();
        return BookingPackageView.builder()
                .packageId(booking.getCarePackageId())
                .name(booking.getPackageName())
                .priceMin(price)
                .priceMax(price)
                .currency(booking.getCurrency() == null ? "AZN" : booking.getCurrency())
                .unit(BookingCreateService.UNIT)
                .build();
    }

    private List<BookingServiceLineView> individualLines(Booking booking, String acceptLanguage) {
        if (booking.getId() == null) {
            return List.of();
        }
        List<BookingIndividualLine> rows = individualLineRepository.findByBooking_IdOrderByIdAsc(booking.getId());
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        String lang = langOf(acceptLanguage);
        List<BookingServiceLineView> lines = new ArrayList<>();
        for (BookingIndividualLine row : rows) {
            lines.add(BookingSelectionViews.line(row, lang));
        }
        return lines;
    }

    private BookingInspectionView inspectionOf(Booking booking) {
        if (booking.getId() == null) {
            return null;
        }
        java.util.Optional<BookingInspection> found = inspectionRepository.findByBooking_Id(booking.getId());
        if (found == null || found.isEmpty()) {
            return null;
        }
        return BookingSelectionViews.inspection(found.get());
    }

    private List<BookingServiceLineView> servicesOf(Booking booking, String acceptLanguage) {
        if (booking.getId() == null) {
            return List.of();
        }
        List<BookingSelectedService> rows = bookingSelectedServiceRepository.findByBooking_IdOrderByIdAsc(booking.getId());
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        String lang = langOf(acceptLanguage);
        List<BookingServiceLineView> lines = new ArrayList<>();
        for (BookingSelectedService row : rows) {
            lines.add(BookingServiceLineView.builder()
                    .name(catalogText(titles(row.getTitleJson()), lang))
                    .priceMin(null)
                    .priceMax(null)
                    .currency("AZN")
                    .unit(BookingCreateService.UNIT)
                    .build());
        }
        return lines;
    }

    private String logoUrl(Partner partner) {
        if (partner == null || partner.getId() == null) {
            return null;
        }
        return partnerPhotoRepository.existsByPartnerId(partner.getId())
                ? LOGO_PATH + partner.getId() : null;
    }

    private String logoUrl(Partner partner, Set<Long> withPhoto) {
        if (partner == null || partner.getId() == null || withPhoto == null || !withPhoto.contains(partner.getId())) {
            return null;
        }
        return LOGO_PATH + partner.getId();
    }

    private Set<Long> partnerIdsWithPhoto(List<Booking> bookings) {
        Set<Long> ids = new LinkedHashSet<>();
        for (Booking booking : bookings) {
            Branch branch = booking.getBranch();
            Partner partner = branch == null ? null : branch.getPartner();
            if (partner != null && partner.getId() != null) {
                ids.add(partner.getId());
            }
        }
        if (ids.isEmpty()) {
            return Set.of();
        }
        List<Long> found = partnerPhotoRepository.findPartnerIdsByPartnerIdIn(ids);
        if (found == null || found.isEmpty()) {
            return Set.of();
        }
        return new LinkedHashSet<>(found);
    }

    private static String canceledBy(String status) {
        if (BookingStatus.CANCELLED.apiValue().equals(status)) {
            return BookingStatus.CANCELLED.apiValue();
        }
        if (BookingStatus.REJECTED.apiValue().equals(status)) {
            return BookingStatus.REJECTED.apiValue();
        }
        return null;
    }

    public static String langOf(String header) {
        if (header == null || header.isBlank()) {
            return "az";
        }
        String value = header.trim().toLowerCase(Locale.ROOT);
        int comma = value.indexOf(',');
        if (comma > 0) {
            value = value.substring(0, comma).trim();
        }
        int dash = value.indexOf('-');
        if (dash > 0) {
            value = value.substring(0, dash);
        }
        return value.isBlank() ? "az" : value;
    }

    static String catalogText(Map<String, String> titles, String lang) {
        if (titles == null || titles.isEmpty()) {
            return null;
        }
        String picked = titles.get(lang);
        if (picked != null && !picked.isBlank()) {
            return picked;
        }
        for (String fallback : List.of("az", "en", "ru")) {
            String value = titles.get(fallback);
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    static final Map<String, String> CUSTOMER_CANCELLED = Map.of(
            "az", "Mən ləğv etdim",
            "en", "I cancelled",
            "ru", "Я отменил"
    );
    static final Map<String, String> SERVICE_REJECTED = Map.of(
            "az", "Avto servis ləğv etdi",
            "en", "The auto service cancelled",
            "ru", "Автосервис отменил"
    );
    static final Map<String, String> NO_SHOW_TITLE = Map.of(
            "az", "Təyin edilmiş vaxtda yaxınlaşmadığınız üçün növbəniz ləğv edildi.",
            "en", "Your appointment was cancelled because you did not arrive at the scheduled time.",
            "ru", "Ваша запись отменена, так как вы не пришли в назначенное время."
    );

    /**
     * tr: code Accept-Language cümləsidir. Başlıq yoxdursa az.
     * en: code is the Accept-Language sentence. Missing header falls back to az.
     */
    static BookingCanceledReasonView canceledReasonOf(Booking booking, String acceptLanguage) {
        if (booking == null || booking.getStatus() == null) {
            return null;
        }
        String status = booking.getStatus().toLowerCase(Locale.ROOT);
        Map<String, String> label;
        if (BookingStatus.NO_SHOW.apiValue().equals(status)) {
            label = NO_SHOW_TITLE;
        } else if (BookingStatus.CANCELLED.apiValue().equals(status)) {
            label = CUSTOMER_CANCELLED;
        } else if (BookingStatus.REJECTED.apiValue().equals(status)) {
            label = SERVICE_REJECTED;
        } else {
            return null;
        }
        String note = BookingSystemNotes.resolve(
                booking.getCancelReasonCode(), booking.getCancelNote(), acceptLanguage);
        if (note != null && note.isBlank()) {
            note = null;
        }
        String lang = langOf(acceptLanguage);
        if (label.get(lang) == null || label.get(lang).isBlank()) {
            lang = "az";
        }
        String sentence = label.get(lang);
        return BookingCanceledReasonView.builder()
                .code(sentence)
                .title(Map.of(lang, sentence))
                .note(note)
                .build();
    }

    private Map<String, String> titles(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, String>>() {});
        } catch (Exception ex) {
            return Map.of("az", json);
        }
    }

    private static String clock(OffsetDateTime utc, String timezone) {
        if (utc == null) {
            return null;
        }
        return utc.atZoneSameInstant(ZoneId.of(timezone)).toLocalTime().format(CLOCK);
    }

    private static String startsAt(OffsetDateTime utc, String timezone) {
        if (utc == null) {
            return null;
        }
        return utc.atZoneSameInstant(ZoneId.of(timezone)).format(STARTS);
    }
}
