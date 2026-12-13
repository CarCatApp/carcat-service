package com.carland.carland_service.hyperreport;

import com.carland.carland_service.util.PlateNumbers;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * tr: Plaka və xidmət günü. Eyni günə iki bron düşərsə bir webhook yalnız birini bağlayır.
 * en: Plate and service day. One webhook closes only one booking when two fall on the same day.
 */
public final class HyperWebhookReportPlan {

    public enum Mark {
        MISSING,
        UNCHECKED,
        ARRIVED
    }

    public record Window(ZonedDateTime start, ZonedDateTime end, LocalDate reportDay) {
    }

    public record BookingIn(
            long id,
            String plate,
            String vin,
            String branch,
            String ref,
            LocalDateTime completedAt,
            LocalDate completedDay
    ) {
    }

    public record WebhookIn(
            long id,
            String plate,
            String vin,
            String branch,
            LocalDateTime arrivedAt,
            LocalDate serviceDay,
            BigDecimal amount
    ) {
    }

    public record BookingLine(
            Mark mark,
            String plate,
            String vin,
            String branch,
            String ref,
            LocalDateTime completedAt,
            LocalDateTime webhookAt,
            BigDecimal amount
    ) {
    }

    public record Result(List<BookingLine> bookings, List<WebhookIn> orphans, int arrived, int missing) {
    }

    private HyperWebhookReportPlan() {
    }

    /** tr: Hesabat günü D-dirsə pəncərə dünən 21:58-dən bu gün 21:58-ə qədərdir. / en: Report day D runs from yesterday 21:58 until today 21:58. */
    public static Window window(ZonedDateTime now) {
        LocalDate day = now.toLocalDate();
        ZonedDateTime end = day.atTime(21, 58).atZone(now.getZone());
        return new Window(end.minusDays(1), end, day);
    }

    public static Result match(List<BookingIn> bookings, List<WebhookIn> webhooks) {
        List<WebhookIn> orderedHooks = new ArrayList<>(webhooks);
        orderedHooks.sort(Comparator
                .comparing(WebhookIn::arrivedAt, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparingLong(WebhookIn::id));
        Map<String, Deque<WebhookIn>> pool = new HashMap<>();
        for (WebhookIn hook : orderedHooks) {
            String key = pairKey(hook.plate(), hook.serviceDay());
            pool.computeIfAbsent(key == null ? "" : key, ignored -> new ArrayDeque<>()).add(hook);
        }

        List<BookingIn> orderedBooks = new ArrayList<>(bookings);
        orderedBooks.sort(Comparator
                .comparing(BookingIn::completedAt, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparingLong(BookingIn::id));

        List<BookingLine> lines = new ArrayList<>();
        int arrived = 0;
        int missing = 0;
        for (BookingIn booking : orderedBooks) {
            if (PlateNumbers.key(booking.plate()).isEmpty()) {
                lines.add(line(Mark.UNCHECKED, booking, null));
                continue;
            }
            String key = pairKey(booking.plate(), booking.completedDay());
            Deque<WebhookIn> queue = key == null ? null : pool.get(key);
            WebhookIn hook = queue == null ? null : queue.pollFirst();
            if (hook == null) {
                missing++;
                lines.add(line(Mark.MISSING, booking, null));
            } else {
                arrived++;
                lines.add(line(Mark.ARRIVED, booking, hook));
            }
        }

        List<WebhookIn> orphans = new ArrayList<>();
        for (Deque<WebhookIn> queue : pool.values()) {
            orphans.addAll(queue);
        }
        orphans.sort(Comparator
                .comparing(WebhookIn::arrivedAt, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparingLong(WebhookIn::id));
        lines.sort(Comparator
                .comparingInt((BookingLine row) -> row.mark().ordinal())
                .thenComparing(BookingLine::completedAt, Comparator.nullsLast(Comparator.naturalOrder())));
        return new Result(lines, orphans, arrived, missing);
    }

    private static String pairKey(String plate, LocalDate day) {
        String key = PlateNumbers.key(plate);
        if (key.isEmpty() || day == null) {
            return null;
        }
        return key + "|" + day;
    }

    private static BookingLine line(Mark mark, BookingIn booking, WebhookIn hook) {
        return new BookingLine(
                mark,
                PlateNumbers.key(booking.plate()),
                booking.vin(),
                booking.branch(),
                booking.ref(),
                booking.completedAt(),
                hook == null ? null : hook.arrivedAt(),
                hook == null ? null : hook.amount());
    }
}
