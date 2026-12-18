package com.carland.carland_service.service;

import com.carland.carland_service.dto.booking.AdminOpsBookingRow;
import com.carland.carland_service.dto.booking.AdminOpsChatRow;
import com.carland.carland_service.dto.booking.AdminOpsPage;
import com.carland.carland_service.dto.booking.AdminOpsSlotRow;
import com.carland.carland_service.entity.Booking;
import com.carland.carland_service.entity.Branch;
import com.carland.carland_service.entity.BranchCarePackage;
import com.carland.carland_service.entity.Calendar;
import com.carland.carland_service.entity.Car;
import com.carland.carland_service.entity.Customer;
import com.carland.carland_service.entity.IndividualService;
import com.carland.carland_service.entity.Partner;
import com.carland.carland_service.entity.Range;
import com.carland.carland_service.enums.BookingStatus;
import com.carland.carland_service.repository.AdminOpsSpec;
import com.carland.carland_service.repository.BookingMessageRepository;
import com.carland.carland_service.repository.BookingRepository;
import com.carland.carland_service.repository.CarRepository;
import com.carland.carland_service.repository.CustomerRepository;
import com.carland.carland_service.repository.RangeRepository;
import com.carland.carland_service.util.PlateNumbers;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.function.Supplier;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * tr: CarCat süper admin listeleri. Partner paneli sorgularına dokunmaz.
 *     Boş branchIds ve partnerIds bütün partnerlerin bütün filiallarıdır. İkisi doluysa kesişim.
 * en: CarCat super-admin lists. Partner-panel queries stay unchanged.
 *     Empty branchIds and partnerIds are every branch of every partner. Both set is the intersection.
 */
@Service
@RequiredArgsConstructor
public class AdminOpsService {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private final BookingRepository bookingRepository;
    private final BookingMessageRepository messageRepository;
    private final RangeRepository rangeRepository;
    private final CustomerRepository customerRepository;
    private final CarRepository carRepository;

    @Transactional(readOnly = true)
    public AdminOpsPage<AdminOpsBookingRow> bookings(int page, List<Long> branchIds, List<Long> partnerIds, String status,
                                                     String ref, String vin, String plate, String firstName, String lastName,
                                                     String phone, String dateFrom, String dateTo) {
        String key = AdminOpsFilters.statusKey(status);
        Page<Booking> found = bookingRepository.findAll(
                AdminOpsSpec.bookings(branchIds, partnerIds, key, ref, vin, plate, firstName, lastName, phone,
                        AdminOpsFilters.dayOrNull(dateFrom), AdminOpsFilters.dayOrNull(dateTo)),
                PageRequest.of(index(page), AdminOpsFilters.PAGE_SIZE));
        Map<Long, Customer> customers = customers(found.getContent());
        Map<Long, Car> cars = cars(found.getContent());
        return pageOf(found, found.getContent().stream().map(row -> bookingRow(row, customers, cars, true)).toList());
    }

    @Transactional(readOnly = true)
    public AdminOpsPage<AdminOpsBookingRow> arrivals(int page, List<Long> branchIds, List<Long> partnerIds, String dayRaw) {
        LocalDate day = AdminOpsFilters.dayOrToday(dayRaw);
        OffsetDateTime from = day.atStartOfDay(AdminOpsFilters.BAKU).toOffsetDateTime();
        OffsetDateTime to = day.plusDays(1).atStartOfDay(AdminOpsFilters.BAKU).toOffsetDateTime();
        Page<Booking> found = bookingRepository.findAll(
                AdminOpsSpec.arrivals(branchIds, partnerIds, from, to),
                PageRequest.of(index(page), AdminOpsFilters.PAGE_SIZE));
        Map<Long, Customer> customers = customers(found.getContent());
        Map<Long, Car> cars = cars(found.getContent());
        return pageOf(found, found.getContent().stream().map(row -> bookingRow(row, customers, cars, true)).toList());
    }

    @Transactional(readOnly = true)
    public AdminOpsPage<AdminOpsChatRow> chat(int page, List<Long> branchIds, List<Long> partnerIds, String q) {
        String needle = AdminOpsFilters.likeNeedle(q);
        Page<Object[]> found = messageRepository.searchAdminInbox(
                AdminOpsFilters.sqlAll(branchIds),
                AdminOpsFilters.sqlIds(branchIds),
                AdminOpsFilters.sqlAll(partnerIds),
                AdminOpsFilters.sqlIds(partnerIds),
                needle,
                AdminOpsFilters.phoneNeedle(q),
                PageRequest.of(index(page), AdminOpsFilters.PAGE_SIZE));
        List<AdminOpsChatRow> rows = found.getContent().stream().map(AdminOpsService::chatRow).toList();
        return pageOf(found, rows);
    }

    @Transactional(readOnly = true)
    public AdminOpsPage<AdminOpsSlotRow> slots(int page, List<Long> branchIds, List<Long> partnerIds, String dayRaw, String service) {
        LocalDate day = AdminOpsFilters.dayOrToday(dayRaw);
        String key = AdminOpsFilters.serviceKey(service);
        Page<Range> found = rangeRepository.findAll(
                AdminOpsSpec.slots(branchIds, partnerIds, day, key),
                PageRequest.of(index(page), AdminOpsFilters.PAGE_SIZE));
        Map<Long, Integer> booked = booked(found.getContent());
        List<AdminOpsSlotRow> rows = found.getContent().stream().map(range -> slotRow(range, booked)).toList();
        return pageOf(found, rows);
    }

    private Map<Long, Integer> booked(List<Range> ranges) {
        List<Long> ids = ranges.stream().map(Range::getRangeId).filter(id -> id != null).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, Integer> out = new HashMap<>();
        for (Object[] row : bookingRepository.countGroupedByRangeIdAndStatusIn(ids, BookingStatus.occupyingCapacity())) {
            if (row == null || row[0] == null) {
                continue;
            }
            out.put((Long) row[0], row[1] == null ? 0 : ((Number) row[1]).intValue());
        }
        return out;
    }

    private AdminOpsBookingRow bookingRow(Booking booking, Map<Long, Customer> customers, Map<Long, Car> cars, boolean withCreated) {
        Customer customer = customers.get(booking.getCustomerUserId());
        Car car = booking.getCarId() == null ? null : cars.get(booking.getCarId());
        Range range = liveRange(live(booking::getRange));
        Calendar calendar = range == null ? null : liveCalendar(live(range::getCalendar));
        Branch branch = liveBranch(live(booking::getBranch));
        Partner partner = partnerOf(branch);
        return AdminOpsBookingRow.builder()
                .ref(dash(booking.getRef()))
                .status(dash(booking.getStatus()))
                .day(calendar == null || calendar.getDay() == null ? "—" : DAY.format(calendar.getDay()))
                .start(clock(range == null ? null : range.getStart()))
                .end(clock(range == null ? null : range.getEnd()))
                .vin(dash(booking.getVin()))
                .plate(car == null ? "—" : dash(PlateNumbers.format(car.getPlateNumber())))
                .firstName(customer == null ? "—" : dash(customer.getName()))
                .lastName(customer == null ? "—" : dash(customer.getSurname()))
                .phone(customer == null ? "—" : dash(customer.getPhoneNumber()))
                .partnerName(partner == null ? "—" : dash(partner.getName()))
                .branchName(branch == null ? "—" : dash(branch.getName()))
                .createdAt(withCreated ? stamp(booking.getCreatedAt()) : "—")
                .build();
    }

    private static AdminOpsChatRow chatRow(Object[] row) {
        String name = text(row[4]);
        String surname = text(row[5]);
        String customer = (name + " " + surname).trim();
        return AdminOpsChatRow.builder()
                .ref(dash(text(row[1])))
                .partnerName(dash(text(row[2])))
                .branchName(dash(text(row[3])))
                .customerName(customer.isEmpty() ? "—" : customer)
                .phone(dash(text(row[6])))
                .preview(preview(text(row[8]), text(row[9])))
                .unread(row[10] instanceof Number number ? number.longValue() : 0L)
                .at(stamp(asTime(row[7])))
                .build();
    }

    private static AdminOpsSlotRow slotRow(Range range, Map<Long, Integer> booked) {
        Calendar calendar = liveCalendar(live(range::getCalendar));
        Branch branch = calendar == null ? null : liveBranch(live(calendar::getBranch));
        Partner partner = partnerOf(branch);
        return AdminOpsSlotRow.builder()
                .partnerName(partner == null ? "—" : dash(partner.getName()))
                .branchName(branch == null ? "—" : dash(branch.getName()))
                .day(calendar == null || calendar.getDay() == null ? "—" : DAY.format(calendar.getDay()))
                .start(clock(range.getStart()))
                .end(clock(range.getEnd()))
                .capacity(range.getWorkerCount())
                .booked(range.getRangeId() == null ? 0 : booked.getOrDefault(range.getRangeId(), 0))
                .status(dash(range.getStatus()))
                .service(serviceLabel(range))
                .dayHidden(Boolean.TRUE.equals(range.getDayHidden()) ? "gizli" : "açıq")
                .build();
    }

    private static String serviceLabel(Range range) {
        if (StaffSlotTargets.REPAIR_INSPECTION.equals(range.getSlotTarget())) {
            return "Təmir";
        }
        BranchCarePackage pack = live(range::getCarePackage);
        String packName = pack == null ? null : live(pack::getName);
        if (packName != null && !packName.isBlank()) {
            return packName;
        }
        IndividualService service = live(range::getIndividualService);
        String code = service == null ? null : live(service::getCode);
        if (code != null && !code.isBlank()) {
            return code;
        }
        return dash(range.getSlotTarget());
    }

    /** tr: Silinmiş şube/partner satırı listeyi düşürmesin. en: A deleted branch or partner must not fail the list. */
    private static <T> T live(Supplier<T> load) {
        try {
            return load.get();
        } catch (EntityNotFoundException ex) {
            return null;
        }
    }

    private static Branch liveBranch(Branch branch) {
        if (branch == null) {
            return null;
        }
        try {
            branch.getName();
            return branch;
        } catch (EntityNotFoundException ex) {
            return null;
        }
    }

    private static Partner partnerOf(Branch branch) {
        if (branch == null) {
            return null;
        }
        Partner partner = live(branch::getPartner);
        if (partner == null) {
            return null;
        }
        try {
            partner.getName();
            return partner;
        } catch (EntityNotFoundException ex) {
            return null;
        }
    }

    private static Range liveRange(Range range) {
        if (range == null) {
            return null;
        }
        try {
            range.getStart();
            return range;
        } catch (EntityNotFoundException ex) {
            return null;
        }
    }

    private static Calendar liveCalendar(Calendar calendar) {
        if (calendar == null) {
            return null;
        }
        try {
            calendar.getDay();
            return calendar;
        } catch (EntityNotFoundException ex) {
            return null;
        }
    }

    private static String preview(String kind, String body) {
        if (body != null && !body.isBlank()) {
            return body;
        }
        return switch (kind == null ? "" : kind) {
            case "image" -> "Şəkil";
            case "file" -> "Fayl";
            case "audio" -> "Səs";
            case "time_proposal" -> "Saat";
            default -> "—";
        };
    }

    private Map<Long, Customer> customers(List<Booking> rows) {
        List<Long> ids = rows.stream().map(Booking::getCustomerUserId).filter(id -> id != null).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, Customer> out = new HashMap<>();
        for (Customer customer : customerRepository.findAllById(ids)) {
            out.put(customer.getUserId(), customer);
        }
        return out;
    }

    private Map<Long, Car> cars(List<Booking> rows) {
        List<Long> ids = rows.stream().map(Booking::getCarId).filter(id -> id != null).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, Car> out = new HashMap<>();
        for (Car car : carRepository.findAllById(ids)) {
            out.put(car.getCarId(), car);
        }
        return out;
    }

    private static <T> AdminOpsPage<T> pageOf(Page<?> found, List<T> items) {
        return AdminOpsPage.<T>builder()
                .page(found.getNumber() + 1)
                .pageSize(found.getSize())
                .total(found.getTotalElements())
                .items(items)
                .build();
    }

    private static int index(int page) {
        return Math.max(page, 1) - 1;
    }

    private static String clock(OffsetDateTime time) {
        if (time == null) {
            return "—";
        }
        return CLOCK.format(time.atZoneSameInstant(AdminOpsFilters.BAKU));
    }

    private static String stamp(OffsetDateTime time) {
        if (time == null) {
            return "—";
        }
        return STAMP.format(time.atZoneSameInstant(AdminOpsFilters.BAKU));
    }

    private static OffsetDateTime asTime(Object value) {
        if (value instanceof OffsetDateTime time) {
            return time;
        }
        if (value instanceof Instant instant) {
            return instant.atOffset(ZoneOffset.UTC);
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toInstant().atOffset(ZoneOffset.UTC);
        }
        if (value instanceof LocalDateTime local) {
            return local.atOffset(ZoneOffset.UTC);
        }
        return null;
    }

    private static String text(Object value) {
        return value == null ? "" : value.toString();
    }

    private static String dash(String value) {
        return value == null || value.isBlank() ? "—" : value;
    }
}
