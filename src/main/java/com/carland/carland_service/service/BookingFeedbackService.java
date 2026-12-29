package com.carland.carland_service.service;

import com.carland.carland_service.dto.booking.AdminBookingFeedbackRow;
import com.carland.carland_service.dto.booking.AdminBranchOption;
import com.carland.carland_service.dto.booking.BookingFeedbackResponse;
import com.carland.carland_service.dto.booking.BookingFeedbackSubmitRequest;
import com.carland.carland_service.dto.booking.StaffBookingFeedbackListRow;
import com.carland.carland_service.dto.booking.StaffBookingFeedbackPage;
import com.carland.carland_service.dto.booking.StaffBookingFeedbackResponse;
import com.carland.carland_service.entity.Booking;
import com.carland.carland_service.entity.BookingFeedback;
import com.carland.carland_service.entity.Branch;
import com.carland.carland_service.entity.Customer;
import com.carland.carland_service.entity.Partner;
import com.carland.carland_service.entity.Range;
import com.carland.carland_service.enums.BookingFeedbackVisibility;
import com.carland.carland_service.exceptions.ConflictException;
import com.carland.carland_service.exceptions.ForbiddenException;
import com.carland.carland_service.exceptions.MissingFieldException;
import com.carland.carland_service.exceptions.ResourceNotFoundException;
import com.carland.carland_service.repository.BookingFeedbackRepository;
import com.carland.carland_service.repository.BookingFeedbackSpec;
import com.carland.carland_service.repository.BookingRepository;
import com.carland.carland_service.repository.BranchRepository;
import com.carland.carland_service.repository.CustomerRepository;
import com.carland.carland_service.repository.PartnerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * tr: Tamamlanınca bir satır açılır. seen reaksiyon sayılmaz. reject ve submit
 *     {@code bookings.feedback_reacted} alanını true yapar ve son durumdur.
 *     Şube ve partner ortalaması submitted puanların toplamı / adedi, bir ondalık.
 * en: One row opens on complete. seen is not a reaction. reject and submit set
 *     {@code bookings.feedback_reacted} and are final.
 *     Branch and partner averages are the sum of submitted scores / the count, one decimal.
 */
@Service
@RequiredArgsConstructor
public class BookingFeedbackService {

    static final ZoneId BAKU = ZoneId.of("Asia/Baku");
    static final int NOTE_MAX = 1000;
    private static final DateTimeFormatter PANEL = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");
    private static final int PAGE_SIZE = 20;

    private final BookingFeedbackRepository feedbackRepository;
    private final BookingRepository bookingRepository;
    private final BranchRepository branchRepository;
    private final PartnerRepository partnerRepository;
    private final CustomerRepository customerRepository;
    private final BookingFeedbackMailService bookingFeedbackMailService;

    /**
     * tr: Tamamlanma ile aynı tranzaksiyada. Satır varsa onu döner, reacted bayrağını geri almaz.
     * en: Same transaction as complete. Returns the existing row and does not clear the reacted flag.
     */
    @Transactional
    public BookingFeedback open(Booking booking) {
        if (booking == null || booking.getId() == null) {
            throw new MissingFieldException("bookingId is required");
        }
        BookingFeedback existing = feedbackRepository.findByBookingId(booking.getId()).orElse(null);
        if (existing != null) {
            return existing;
        }
        Branch branch = booking.getBranch();
        if (branch == null || branch.getId() == null) {
            throw new ConflictException("booking has no branch");
        }
        if (booking.getCustomerUserId() == null) {
            throw new ConflictException("booking has no customer");
        }
        Partner partner = branch.getPartner();
        BookingFeedback saved = feedbackRepository.saveAndFlush(BookingFeedback.builder()
                .bookingId(booking.getId())
                .branchId(branch.getId())
                .partnerId(partner == null ? null : partner.getId())
                .customerUserId(booking.getCustomerUserId())
                .visibilityStatus(BookingFeedbackVisibility.SENT.apiValue())
                .createdAt(OffsetDateTime.now())
                .build());
        booking.setFeedbackReacted(false);
        return saved;
    }

    @Transactional
    public BookingFeedbackResponse seen(Long userId, String bookingKey) {
        Owned owned = owned(userId, bookingKey);
        String status = owned.feedback().getVisibilityStatus();
        if (BookingFeedbackVisibility.is(status, BookingFeedbackVisibility.REJECTED)
                || BookingFeedbackVisibility.is(status, BookingFeedbackVisibility.SUBMITTED)) {
            throw new ConflictException("feedback already closed");
        }
        if (BookingFeedbackVisibility.is(status, BookingFeedbackVisibility.SENT)) {
            owned.feedback().setVisibilityStatus(BookingFeedbackVisibility.SEEN.apiValue());
            if (owned.feedback().getSeenAt() == null) {
                owned.feedback().setSeenAt(OffsetDateTime.now());
            }
            feedbackRepository.saveAndFlush(owned.feedback());
        }
        return view(owned.booking(), owned.feedback());
    }

    @Transactional
    public BookingFeedbackResponse reject(Long userId, String bookingKey) {
        Owned owned = owned(userId, bookingKey);
        String status = owned.feedback().getVisibilityStatus();
        if (BookingFeedbackVisibility.is(status, BookingFeedbackVisibility.SUBMITTED)) {
            throw new ConflictException("feedback already submitted");
        }
        boolean firstClose = !BookingFeedbackVisibility.is(status, BookingFeedbackVisibility.REJECTED);
        if (firstClose) {
            owned.feedback().setVisibilityStatus(BookingFeedbackVisibility.REJECTED.apiValue());
            owned.feedback().setRating(null);
            owned.feedback().setNote(null);
            if (owned.feedback().getReactedAt() == null) {
                owned.feedback().setReactedAt(OffsetDateTime.now());
            }
            feedbackRepository.saveAndFlush(owned.feedback());
        }
        markReacted(owned.booking());
        if (firstClose) {
            mailAfterCommit(owned.feedback().getId());
        }
        return view(owned.booking(), owned.feedback());
    }

    @Transactional
    public BookingFeedbackResponse submit(Long userId, String bookingKey, BookingFeedbackSubmitRequest request) {
        return applySubmit(owned(userId, bookingKey), request);
    }

    @Transactional
    public BookingFeedbackResponse submitByCarIds(Collection<Long> carIds, String bookingKey,
                                                  BookingFeedbackSubmitRequest request) {
        return applySubmit(ownedByCarIds(carIds, bookingKey), request);
    }

    private BookingFeedbackResponse applySubmit(Owned owned, BookingFeedbackSubmitRequest request) {
        String status = owned.feedback().getVisibilityStatus();
        if (BookingFeedbackVisibility.is(status, BookingFeedbackVisibility.REJECTED)) {
            throw new ConflictException("feedback already rejected");
        }
        if (BookingFeedbackVisibility.is(status, BookingFeedbackVisibility.SUBMITTED)) {
            throw new ConflictException("feedback already submitted");
        }
        int score = requireRating(request == null ? null : request.getRating());
        String note = normalizeNote(request == null ? null : request.getNote());
        OffsetDateTime now = OffsetDateTime.now();
        owned.feedback().setVisibilityStatus(BookingFeedbackVisibility.SUBMITTED.apiValue());
        owned.feedback().setRating(score);
        owned.feedback().setNote(note);
        if (owned.feedback().getSeenAt() == null) {
            owned.feedback().setSeenAt(now);
        }
        if (owned.feedback().getReactedAt() == null) {
            owned.feedback().setReactedAt(now);
        }
        feedbackRepository.saveAndFlush(owned.feedback());
        markReacted(owned.booking());
        refreshAverages(owned.feedback());
        mailAfterCommit(owned.feedback().getId());
        return view(owned.booking(), owned.feedback());
    }

    @Transactional(readOnly = true)
    public StaffBookingFeedbackResponse staffView(Booking booking) {
        BookingFeedback row = booking == null || booking.getId() == null
                ? null
                : feedbackRepository.findByBookingId(booking.getId()).orElse(null);
        StaffBookingFeedbackResponse.StaffBookingFeedbackResponseBuilder out = StaffBookingFeedbackResponse.builder()
                .bookingId(booking == null ? null : booking.getId())
                .ref(booking == null ? null : booking.getRef());
        if (row == null) {
            return out.build();
        }
        return out
                .bookingFeedbackId(row.getId())
                .visibilityStatus(row.getVisibilityStatus())
                .rating(row.getRating())
                .note(row.getNote())
                .createdAt(panelClock(row.getCreatedAt()))
                .reactedAt(panelClock(row.getReactedAt()))
                .build();
    }

    @Transactional(readOnly = true)
    public Map<Long, BookingFeedback> byBookingIds(Collection<Long> bookingIds) {
        if (bookingIds == null || bookingIds.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = bookingIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, BookingFeedback> out = new HashMap<>();
        for (BookingFeedback row : feedbackRepository.findByBookingIdIn(ids)) {
            if (row.getBookingId() != null) {
                out.put(row.getBookingId(), row);
            }
        }
        return out;
    }

    /**
     * tr: Boş filial və partner siyahısı bütün sətirlərdir. sent, seen, rejected və submitted hamısı düşür.
     * en: Empty branch and partner lists are every row. sent, seen, rejected and submitted are all included.
     */
    @Transactional(readOnly = true)
    public StaffBookingFeedbackPage staffPage(Collection<Long> branchIds, Collection<Long> partnerIds, int page) {
        int requested = Math.max(page, 1);
        Page<BookingFeedback> found = feedbackRepository.findAll(
                BookingFeedbackSpec.filter(branchIds, partnerIds, "all", null, null, null, null),
                PageRequest.of(requested - 1, PAGE_SIZE, Sort.by(Sort.Direction.DESC, "id")));
        Map<Long, Booking> bookings = bookingsOf(found.getContent());
        Map<Long, Customer> customers = customersOf(found.getContent());
        Map<Long, Branch> branches = branchesOf(found.getContent());
        List<StaffBookingFeedbackListRow> items = found.getContent().stream()
                .map(row -> toStaffRow(row, bookings, customers, branches))
                .toList();
        return StaffBookingFeedbackPage.builder()
                .items(items)
                .page(requested)
                .pageSize(PAGE_SIZE)
                .total(found.getTotalElements())
                .totalPages(Math.max(found.getTotalPages(), 1))
                .build();
    }

    @Transactional(readOnly = true)
    public Page<AdminBookingFeedbackRow> adminPage(int page, Long branchId, String kind, String name, String surname,
                                                   String phone, String vin) {
        return adminPage(page, branchId == null ? List.of() : List.of(branchId), List.of(), kind, name, surname, phone, vin);
    }

    /**
     * tr: Boş listeler bütün partnerlerin bütün filiallarıdır. İkisi doluysa kesişim.
     * en: Empty lists are every branch of every partner. Both set is the intersection.
     */
    @Transactional(readOnly = true)
    public Page<AdminBookingFeedbackRow> adminPage(int page, Collection<Long> branchIds, Collection<Long> partnerIds,
                                                   String kind, String name, String surname, String phone, String vin) {
        int index = Math.max(page, 1) - 1;
        Page<BookingFeedback> found = feedbackRepository.findAll(
                BookingFeedbackSpec.filter(branchIds, partnerIds, kindOf(kind), blankToNull(name), blankToNull(surname),
                        blankToNull(phone), blankToNull(vin)),
                PageRequest.of(index, PAGE_SIZE, Sort.by(Sort.Direction.DESC, "id")));
        Map<Long, Booking> bookings = bookingsOf(found.getContent());
        Map<Long, Customer> customers = customersOf(found.getContent());
        Map<Long, Branch> branches = branchesOf(found.getContent());
        return found.map(row -> toAdminRow(row, bookings, customers, branches));
    }

    @Transactional(readOnly = true)
    public List<AdminBranchOption> adminBranches() {
        return branchRepository.findWithBookingFeedback().stream()
                .map(branch -> AdminBranchOption.builder()
                        .id(branch.getId())
                        .label(branchLabel(branch))
                        .build())
                .toList();
    }

    static int requireRating(Integer rating) {
        if (rating == null) {
            throw MissingFieldException.required("rating");
        }
        if (rating < 1 || rating > 5) {
            throw new MissingFieldException("rating must be from 1 to 5");
        }
        return rating;
    }

    /** tr: Boş ve yalnız boşluk null. Kırpımdan sonra 1 karakter reddedilir. en: Blank is null. One character after trim is rejected. */
    static String normalizeNote(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        int count = trimmed.codePointCount(0, trimmed.length());
        if (count < 2) {
            throw new MissingFieldException("note must be at least 2 characters");
        }
        if (count > NOTE_MAX) {
            throw new MissingFieldException("note must be at most 1000 characters");
        }
        return trimmed;
    }

    private void refreshAverages(BookingFeedback row) {
        if (row.getBranchId() == null) {
            return;
        }
        Branch branch = branchRepository.findById(row.getBranchId()).orElse(null);
        if (branch == null) {
            return;
        }
        apply(branch, scores(feedbackRepository.findByBranchIdAndVisibilityStatus(
                branch.getId(), BookingFeedbackVisibility.SUBMITTED.apiValue())));
        branchRepository.save(branch);
        Partner partner = branch.getPartner();
        if (partner == null || partner.getId() == null) {
            return;
        }
        apply(partner, scores(feedbackRepository.findByPartnerIdAndVisibilityStatus(
                partner.getId(), BookingFeedbackVisibility.SUBMITTED.apiValue())));
        partnerRepository.save(partner);
    }

    private static List<Integer> scores(List<BookingFeedback> rows) {
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        return rows.stream()
                .map(BookingFeedback::getRating)
                .filter(Objects::nonNull)
                .toList();
    }

    private static void apply(Branch branch, List<Integer> scores) {
        branch.setRating(average(scores));
        branch.setRatingCount((long) scores.size());
    }

    private static void apply(Partner partner, List<Integer> scores) {
        partner.setRating(average(scores));
        partner.setRatingCount((long) scores.size());
    }

    static Double average(List<Integer> scores) {
        if (scores == null || scores.isEmpty()) {
            return null;
        }
        double avg = scores.stream().mapToInt(Integer::intValue).average().orElse(0d);
        return Math.round(avg * 10d) / 10d;
    }

    private void mailAfterCommit(Long feedbackId) {
        if (feedbackId == null) {
            return;
        }
        Runnable send = () -> {
            try {
                bookingFeedbackMailService.send(feedbackId);
            } catch (Exception ignored) {
                // Mail cavabı geri almır. Səbəb mail servisində loglanır.
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send.run();
                }
            });
        } else {
            send.run();
        }
    }

    private void markReacted(Booking booking) {
        if (!Boolean.TRUE.equals(booking.getFeedbackReacted())) {
            booking.setFeedbackReacted(true);
            bookingRepository.save(booking);
        }
    }

    private Owned owned(Long userId, String bookingKey) {
        if (userId == null) {
            throw MissingFieldException.required("X-User-Id");
        }
        Booking booking = loadBooking(bookingKey);
        if (booking.getCustomerUserId() == null || !booking.getCustomerUserId().equals(userId)) {
            throw new ForbiddenException("booking is not yours");
        }
        BookingFeedback feedback = feedbackRepository.findByBookingId(booking.getId())
                .orElseThrow(() -> new ResourceNotFoundException("booking feedback not found"));
        return new Owned(booking, feedback);
    }

    private Owned ownedByCarIds(Collection<Long> carIds, String bookingKey) {
        Booking booking = loadBooking(bookingKey);
        if (booking.getCarId() == null || carIds == null || !carIds.contains(booking.getCarId())) {
            throw new ResourceNotFoundException("booking not found");
        }
        BookingFeedback feedback = feedbackRepository.findByBookingId(booking.getId())
                .orElseThrow(() -> new ResourceNotFoundException("booking feedback not found"));
        return new Owned(booking, feedback);
    }

    private Booking loadBooking(String bookingKey) {
        if (bookingKey == null || bookingKey.isBlank()) {
            throw MissingFieldException.required("bookingId");
        }
        String key = bookingKey.trim();
        if (key.regionMatches(true, 0, "CC-", 0, 3)) {
            return bookingRepository.findByRef(key.toUpperCase(Locale.ROOT))
                    .orElseThrow(() -> new ResourceNotFoundException("booking not found"));
        }
        Long id;
        try {
            id = Long.valueOf(key);
        } catch (NumberFormatException ex) {
            throw new ResourceNotFoundException("booking not found");
        }
        return bookingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("booking not found"));
    }

    private static BookingFeedbackResponse view(Booking booking, BookingFeedback row) {
        return BookingFeedbackResponse.builder()
                .bookingId(booking.getId())
                .bookingFeedbackId(row.getId())
                .visibilityStatus(row.getVisibilityStatus())
                .feedbackReacted(booking.getFeedbackReacted())
                .rating(row.getRating())
                .note(row.getNote())
                .build();
    }

    private Map<Long, Booking> bookingsOf(List<BookingFeedback> rows) {
        List<Long> ids = rows.stream().map(BookingFeedback::getBookingId).filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, Booking> out = new HashMap<>();
        for (Booking booking : bookingRepository.findAllById(ids)) {
            out.put(booking.getId(), booking);
        }
        return out;
    }

    private Map<Long, Customer> customersOf(List<BookingFeedback> rows) {
        List<Long> ids = rows.stream().map(BookingFeedback::getCustomerUserId).filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, Customer> out = new HashMap<>();
        for (Customer customer : customerRepository.findAllById(ids)) {
            out.put(customer.getUserId(), customer);
        }
        return out;
    }

    private Map<Long, Branch> branchesOf(List<BookingFeedback> rows) {
        List<Long> ids = rows.stream().map(BookingFeedback::getBranchId).filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, Branch> out = new HashMap<>();
        for (Branch branch : branchRepository.findAllById(ids)) {
            out.put(branch.getId(), branch);
        }
        return out;
    }

    private StaffBookingFeedbackListRow toStaffRow(BookingFeedback row, Map<Long, Booking> bookings,
                                                   Map<Long, Customer> customers, Map<Long, Branch> branches) {
        Booking booking = bookings.get(row.getBookingId());
        Customer customer = customers.get(row.getCustomerUserId());
        Branch branch = branches.get(row.getBranchId());
        Range range = booking == null ? null : booking.getRange();
        return StaffBookingFeedbackListRow.builder()
                .bookingId(row.getBookingId())
                .ref(booking == null ? null : booking.getRef())
                .bookingFeedbackId(row.getId())
                .visibilityStatus(row.getVisibilityStatus())
                .rating(row.getRating())
                .note(row.getNote())
                .createdAt(panelClock(row.getCreatedAt()))
                .reactedAt(panelClock(row.getReactedAt()))
                .customerName(customerName(customer))
                .branchId(row.getBranchId())
                .branchName(branch == null ? null : blankToNull(branch.getName()))
                .appointment(panelClock(range == null ? null : range.getStart()))
                .build();
    }

    private static String customerName(Customer customer) {
        if (customer == null) {
            return null;
        }
        String name = customer.getName() == null ? "" : customer.getName().trim();
        String surname = customer.getSurname() == null ? "" : customer.getSurname().trim();
        String joined = (name + " " + surname).trim();
        return joined.isEmpty() ? null : joined;
    }

    private AdminBookingFeedbackRow toAdminRow(BookingFeedback row, Map<Long, Booking> bookings,
                                               Map<Long, Customer> customers, Map<Long, Branch> branches) {
        Booking booking = bookings.get(row.getBookingId());
        Customer customer = customers.get(row.getCustomerUserId());
        Branch branch = branches.get(row.getBranchId());
        Partner partner = branch == null ? null : branch.getPartner();
        Range range = booking == null ? null : booking.getRange();
        return AdminBookingFeedbackRow.builder()
                .id(row.getId())
                .visibilityStatus(row.getVisibilityStatus())
                .rating(row.getRating() == null ? "—" : Integer.toString(row.getRating()))
                .note(row.getNote() == null || row.getNote().isBlank() ? "—" : row.getNote())
                .ref(booking == null || booking.getRef() == null ? "—" : booking.getRef())
                .appointment(dash(panelClock(range == null ? null : range.getStart())))
                .completedAt(dash(panelClock(booking == null ? null : booking.getCompletedTime())))
                .reactedAt(dash(panelClock(row.getReactedAt())))
                .branchName(branch == null || branch.getName() == null ? "—" : branch.getName())
                .partnerName(partner == null || partner.getName() == null ? "—" : partner.getName())
                .name(customer == null || customer.getName() == null || customer.getName().isBlank() ? "—" : customer.getName())
                .surname(customer == null || customer.getSurname() == null || customer.getSurname().isBlank() ? "—" : customer.getSurname())
                .phone(customer == null || customer.getPhoneNumber() == null ? "—" : customer.getPhoneNumber())
                .vin(booking == null || booking.getVin() == null || booking.getVin().isBlank() ? "—" : booking.getVin())
                .build();
    }

    private static String branchLabel(Branch branch) {
        Partner partner = branch.getPartner();
        String partnerName = partner == null || partner.getName() == null ? "" : partner.getName().trim();
        String branchName = branch.getName() == null ? "" : branch.getName().trim();
        if (partnerName.isEmpty()) {
            return branchName;
        }
        if (branchName.isEmpty()) {
            return partnerName;
        }
        return partnerName + " — " + branchName;
    }

    static String panelClock(OffsetDateTime time) {
        if (time == null) {
            return null;
        }
        return PANEL.format(time.atZoneSameInstant(BAKU));
    }

    private static String dash(String value) {
        return value == null || value.isBlank() ? "—" : value;
    }

    private static String kindOf(String raw) {
        if (raw == null) {
            return "all";
        }
        String kind = raw.trim().toLowerCase(Locale.ROOT);
        if ("rating".equals(kind) || "note".equals(kind)) {
            return kind;
        }
        return "all";
    }

    private static String blankToNull(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private record Owned(Booking booking, BookingFeedback feedback) {
    }
}
