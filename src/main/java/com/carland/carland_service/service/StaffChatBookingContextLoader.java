package com.carland.carland_service.service;

import com.carland.carland_service.dto.booking.ChatActiveBooking;
import com.carland.carland_service.dto.booking.StaffChatBookingContext;
import com.carland.carland_service.dto.booking.StaffChatThreadView;
import com.carland.carland_service.entity.BookingItem;
import com.carland.carland_service.entity.Car;
import com.carland.carland_service.enums.BookingStatus;
import com.carland.carland_service.repository.BookingItemRepository;
import com.carland.carland_service.repository.BookingRepository;
import com.carland.carland_service.repository.CarRepository;
import com.carland.carland_service.util.PlateNumbers;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * tr: Sohbet satırına müşterinin şubedeki en uygun aktif rezervasyonunu yazar.
 *     Satırın kendi rezervasyonu aktifse o durur. Değilse en yakın gelecek olan.
 *     Aktif yoksa booking null kalır. otherActiveBookings, gösterilenin dışındaki sayıdır.
 * en: Writes the customer's best active booking at the branch onto a chat row.
 *     The row's own booking stays when it is active. Otherwise the nearest upcoming one.
 *     booking stays null when none is active. otherActiveBookings counts the rest.
 */
@Service
@RequiredArgsConstructor
public class StaffChatBookingContextLoader {

    static final List<String> ACTIVE = List.of(
            BookingStatus.PENDING.apiValue(),
            BookingStatus.CONFIRMED.apiValue(),
            BookingStatus.AUTO_ACCEPTED.apiValue(),
            BookingStatus.PROCESSING.apiValue(),
            "accepted");

    private static final DateTimeFormatter SLOT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");

    private final BookingRepository bookingRepository;
    private final BookingItemRepository bookingItemRepository;
    private final CarRepository carRepository;

    public record Featured(Long bookingId, int otherActiveBookings) {
    }

    public record Snapshot(StaffChatBookingContext booking, int otherActiveBookings) {
    }

    @Transactional(readOnly = true)
    public void attach(Long branchId, List<StaffChatThreadView> threads) {
        if (branchId == null || threads == null || threads.isEmpty()) {
            return;
        }
        List<Long> customers = threads.stream()
                .map(StaffChatThreadView::getCustomerUserId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (customers.isEmpty()) {
            return;
        }
        List<ChatActiveBooking> rows = bookingRepository.findActiveForChat(branchId, customers, ACTIVE);
        Map<Long, List<ChatActiveBooking>> byCustomer = new HashMap<>();
        for (ChatActiveBooking row : rows) {
            if (row.customerUserId() == null) {
                continue;
            }
            byCustomer.computeIfAbsent(row.customerUserId(), id -> new ArrayList<>()).add(row);
        }
        Map<Long, StaffChatBookingContext> contexts = contextsOf(rows);
        OffsetDateTime now = OffsetDateTime.now();
        for (StaffChatThreadView thread : threads) {
            List<ChatActiveBooking> active = byCustomer.getOrDefault(thread.getCustomerUserId(), List.of());
            Featured featured = choose(thread.getBookingId(), active, now);
            thread.setOtherActiveBookings(featured.otherActiveBookings());
            thread.setBooking(featured.bookingId() == null ? null : contexts.get(featured.bookingId()));
        }
    }

    @Transactional(readOnly = true)
    public Snapshot snapshot(Long branchId, Long customerUserId, Long threadBookingId) {
        if (branchId == null || customerUserId == null) {
            return new Snapshot(null, 0);
        }
        List<ChatActiveBooking> rows = bookingRepository.findActiveForChat(
                branchId, List.of(customerUserId), ACTIVE);
        Featured featured = choose(threadBookingId, rows, OffsetDateTime.now());
        StaffChatBookingContext booking = featured.bookingId() == null
                ? null
                : contextsOf(rows).get(featured.bookingId());
        return new Snapshot(booking, featured.otherActiveBookings());
    }

    /**
     * tr: Satırın rezervasyonu listede ise o seçilir. Değilse start'ı şimdiye eşit ya da sonra olanların en yakını.
     *     Hepsi geçmişteyse en son start. other, seçilenin dışındaki aktif sayıdır.
     * en: The row's booking wins when it is in the list. Otherwise the soonest start at or after now.
     *     If every start is in the past, the latest start wins. other counts the active rows besides the pick.
     */
    static Featured choose(Long threadBookingId, List<ChatActiveBooking> active, OffsetDateTime now) {
        if (active == null || active.isEmpty()) {
            return new Featured(null, 0);
        }
        ChatActiveBooking own = null;
        if (threadBookingId != null) {
            for (ChatActiveBooking row : active) {
                if (threadBookingId.equals(row.id())) {
                    own = row;
                    break;
                }
            }
        }
        ChatActiveBooking picked = own != null ? own : nearest(active, now);
        int other = Math.max(0, active.size() - 1);
        return new Featured(picked.id(), other);
    }

    private static ChatActiveBooking nearest(List<ChatActiveBooking> active, OffsetDateTime now) {
        OffsetDateTime clock = now == null ? OffsetDateTime.now() : now;
        ChatActiveBooking upcoming = null;
        ChatActiveBooking latestPast = null;
        for (ChatActiveBooking row : active) {
            if (row.start() == null) {
                continue;
            }
            if (!row.start().isBefore(clock)) {
                if (upcoming == null || row.start().isBefore(upcoming.start())) {
                    upcoming = row;
                }
            } else if (latestPast == null || row.start().isAfter(latestPast.start())) {
                latestPast = row;
            }
        }
        if (upcoming != null) {
            return upcoming;
        }
        if (latestPast != null) {
            return latestPast;
        }
        return active.get(0);
    }

    private Map<Long, StaffChatBookingContext> contextsOf(List<ChatActiveBooking> rows) {
        if (rows == null || rows.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = rows.stream().map(ChatActiveBooking::id).filter(Objects::nonNull).toList();
        Map<Long, List<String>> titles = titles(ids);
        Map<Long, String> plates = plates(rows);
        Map<Long, StaffChatBookingContext> out = new HashMap<>();
        for (ChatActiveBooking row : rows) {
            if (row.id() == null) {
                continue;
            }
            out.put(row.id(), StaffChatBookingContext.builder()
                    .bookingId(row.id())
                    .bookingNumber(row.ref())
                    .services(servicesOf(row.packageName(), titles.get(row.id())))
                    .slotStart(row.start() == null ? null : SLOT.format(row.start()))
                    .status(row.status())
                    .vehicle(vehicleOf(row.carBrand(), row.carModel(), plates.get(row.carId())))
                    .build());
        }
        return out;
    }

    private Map<Long, List<String>> titles(Collection<Long> bookingIds) {
        Map<Long, List<String>> titles = new HashMap<>();
        if (bookingIds.isEmpty()) {
            return titles;
        }
        for (BookingItem item : bookingItemRepository.findByBooking_IdIn(bookingIds)) {
            if (item.getBooking() == null || item.getBooking().getId() == null) {
                continue;
            }
            if (!StringUtils.hasText(item.getTitleSnapshot())) {
                continue;
            }
            titles.computeIfAbsent(item.getBooking().getId(), id -> new ArrayList<>())
                    .add(item.getTitleSnapshot().trim());
        }
        return titles;
    }

    private Map<Long, String> plates(List<ChatActiveBooking> rows) {
        List<Long> carIds = rows.stream().map(ChatActiveBooking::carId).filter(Objects::nonNull).distinct().toList();
        if (carIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> plates = new HashMap<>();
        for (Car car : carRepository.findAllById(carIds)) {
            plates.put(car.getCarId(), car.getPlateNumber());
        }
        return plates;
    }

    private static List<String> servicesOf(String packageName, List<String> titles) {
        Set<String> names = new LinkedHashSet<>();
        if (StringUtils.hasText(packageName)) {
            names.add(packageName.trim());
        }
        if (titles != null) {
            for (String title : titles) {
                if (StringUtils.hasText(title)) {
                    names.add(title.trim());
                }
            }
        }
        return List.copyOf(names);
    }

    static String vehicleOf(String brand, String model, String plate) {
        String name = join(brand, model);
        String formatted = PlateNumbers.format(plate);
        if (StringUtils.hasText(name) && StringUtils.hasText(formatted)) {
            return name + " · " + formatted;
        }
        if (StringUtils.hasText(name)) {
            return name;
        }
        return StringUtils.hasText(formatted) ? formatted : null;
    }

    private static String join(String left, String right) {
        String a = StringUtils.hasText(left) ? left.trim() : "";
        String b = StringUtils.hasText(right) ? right.trim() : "";
        String both = (a + " " + b).trim();
        return both.isEmpty() ? null : both;
    }
}
