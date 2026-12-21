package com.carland.carland_service.service;

import com.carland.carland_service.dto.booking.BookingActor;
import com.carland.carland_service.dto.booking.BookingChangeItem;
import com.carland.carland_service.dto.booking.BookingHistoryResponse;
import com.carland.carland_service.dto.booking.BookingTimelineItem;
import com.carland.carland_service.entity.Booking;
import com.carland.carland_service.entity.BookingChangeLog;
import com.carland.carland_service.entity.BookingStatusHistory;
import com.carland.carland_service.entity.Range;
import com.carland.carland_service.enums.BookingStatus;
import com.carland.carland_service.repository.BookingChangeLogRepository;
import com.carland.carland_service.repository.BookingStatusHistoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * tr: Rezerv status keçidi və sahə dəyişikliyi bir yerdən yazılır. Timeline buradan oxunur.
 * en: Booking status transitions and field changes are written here. The timeline is read here.
 */
@Service
@RequiredArgsConstructor
public class BookingAuditService {

    static final String CREATED = "created";
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ISO_OFFSET_DATE_TIME;

    private final BookingStatusHistoryRepository historyRepository;
    private final BookingChangeLogRepository changeLogRepository;

    @Transactional
    public void recordCreated(Booking booking, BookingActor actor) {
        if (booking == null || booking.getId() == null) {
            return;
        }
        String to = statusOf(booking);
        recordStatus(booking, null, to, actor, null, booking.getCreatedAt());
    }

    @Transactional
    public void recordStatus(Booking booking, String fromStatus, String toStatus, BookingActor actor, String reason) {
        recordStatus(booking, fromStatus, toStatus, actor, reason, OffsetDateTime.now());
    }

    @Transactional
    public void recordStatus(Booking booking, String fromStatus, String toStatus, BookingActor actor,
                             String reason, OffsetDateTime when) {
        if (booking == null || booking.getId() == null || toStatus == null || toStatus.isBlank()) {
            return;
        }
        BookingActor who = actor == null ? BookingActor.system() : actor;
        OffsetDateTime at = when == null ? OffsetDateTime.now() : when;
        historyRepository.save(BookingStatusHistory.builder()
                .bookingId(booking.getId())
                .fromStatus(blankToNull(fromStatus))
                .toStatus(toStatus.trim().toLowerCase())
                .changedAt(at)
                .changedById(who.id())
                .changedByRole(roleOf(who))
                .reason(clip(reason, 500))
                .build());
        recordChange(booking, "status", fromStatus, toStatus, who, at);
        if (reason != null && !reason.isBlank()) {
            recordChange(booking, "reason", null, reason, who, at);
        }
    }

    @Transactional
    public void recordChange(Booking booking, String field, String oldValue, String newValue, BookingActor actor) {
        recordChange(booking, field, oldValue, newValue, actor, OffsetDateTime.now());
    }

    @Transactional
    public void recordChange(Booking booking, String field, String oldValue, String newValue,
                             BookingActor actor, OffsetDateTime when) {
        if (booking == null || booking.getId() == null || field == null || field.isBlank()) {
            return;
        }
        String before = clip(oldValue, 1000);
        String after = clip(newValue, 1000);
        if (Objects.equals(before, after)) {
            return;
        }
        BookingActor who = actor == null ? BookingActor.system() : actor;
        changeLogRepository.save(BookingChangeLog.builder()
                .bookingId(booking.getId())
                .field(field.trim())
                .oldValue(before)
                .newValue(after)
                .changedAt(when == null ? OffsetDateTime.now() : when)
                .changedById(who.id())
                .changedByRole(roleOf(who))
                .build());
    }

    @Transactional(readOnly = true)
    public List<BookingTimelineItem> timeline(Booking booking) {
        if (booking == null || booking.getId() == null) {
            return List.of();
        }
        return buildTimeline(booking, historyRepository.findByBookingIdOrderByChangedAtAscIdAsc(booking.getId()));
    }

    @Transactional(readOnly = true)
    public Map<Long, List<BookingTimelineItem>> timelines(Collection<Booking> bookings) {
        Map<Long, List<BookingTimelineItem>> out = new HashMap<>();
        if (bookings == null || bookings.isEmpty()) {
            return out;
        }
        List<Long> ids = bookings.stream().map(Booking::getId).filter(Objects::nonNull).toList();
        Map<Long, List<BookingStatusHistory>> byId = new HashMap<>();
        if (!ids.isEmpty()) {
            for (BookingStatusHistory row : historyRepository.findByBookingIdInOrderByChangedAtAscIdAsc(ids)) {
                byId.computeIfAbsent(row.getBookingId(), key -> new ArrayList<>()).add(row);
            }
        }
        for (Booking booking : bookings) {
            if (booking == null || booking.getId() == null) {
                continue;
            }
            out.put(booking.getId(), buildTimeline(booking, byId.getOrDefault(booking.getId(), List.of())));
        }
        return out;
    }

    @Transactional(readOnly = true)
    public BookingHistoryResponse history(Booking booking) {
        List<BookingChangeItem> changes = new ArrayList<>();
        if (booking != null && booking.getId() != null) {
            for (BookingChangeLog row : changeLogRepository.findByBookingIdOrderByChangedAtAscIdAsc(booking.getId())) {
                changes.add(BookingChangeItem.builder()
                        .field(row.getField())
                        .oldValue(row.getOldValue())
                        .newValue(row.getNewValue())
                        .changedAt(stamp(row.getChangedAt()))
                        .changedById(row.getChangedById())
                        .changedByRole(row.getChangedByRole())
                        .build());
            }
        }
        return BookingHistoryResponse.builder()
                .bookingId(booking == null ? null : booking.getId())
                .appointmentAt(stamp(appointmentAt(booking)))
                .timeline(timeline(booking))
                .changes(changes)
                .build();
    }

    public static String appointmentStamp(Booking booking) {
        return stamp(appointmentAt(booking));
    }

    List<BookingTimelineItem> buildTimeline(Booking booking, List<BookingStatusHistory> rows) {
        List<BookingTimelineItem> items = new ArrayList<>();
        OffsetDateTime created = booking.getCreatedAt();
        items.add(BookingTimelineItem.builder()
                .status(CREATED)
                .at(stamp(created))
                .build());
        if (rows == null || rows.isEmpty()) {
            items.addAll(legacySteps(booking));
        } else {
            OffsetDateTime lastProcessing = null;
            OffsetDateTime previousAt = created;
            String previousStatus = CREATED;
            for (BookingStatusHistory row : rows) {
                String to = statusOf(row.getToStatus());
                if (BookingStatus.PENDING.apiValue().equals(to) && row.getFromStatus() == null) {
                    previousAt = row.getChangedAt() == null ? previousAt : row.getChangedAt();
                    previousStatus = to;
                    continue;
                }
                items.add(step(booking, to, row.getChangedAt(), previousAt, lastProcessing,
                        previousStatus, row.getChangedByRole(), row.getReason(), false));
                if (BookingStatus.PROCESSING.apiValue().equals(to) && row.getChangedAt() != null) {
                    lastProcessing = row.getChangedAt();
                }
                if (row.getChangedAt() != null) {
                    previousAt = row.getChangedAt();
                }
                previousStatus = to;
            }
        }
        markLive(booking, items);
        return items;
    }

    private List<BookingTimelineItem> legacySteps(Booking booking) {
        List<BookingTimelineItem> items = new ArrayList<>();
        String status = statusOf(booking);
        OffsetDateTime created = booking.getCreatedAt();
        OffsetDateTime accepted = booking.getAcceptedTime();
        boolean readyOrLater = BookingStatus.CONFIRMED.apiValue().equals(status)
                || BookingStatus.AUTO_ACCEPTED.apiValue().equals(status)
                || BookingStatus.PROCESSING.apiValue().equals(status)
                || BookingStatus.COMPLETED.apiValue().equals(status)
                || BookingStatus.NO_SHOW.apiValue().equals(status);
        if (readyOrLater || accepted != null) {
            String ready = BookingStatus.AUTO_ACCEPTED.apiValue().equals(status)
                    || (booking.getRange() != null && "instant".equalsIgnoreCase(booking.getRange().getBookingMode()))
                    ? BookingStatus.AUTO_ACCEPTED.apiValue()
                    : BookingStatus.CONFIRMED.apiValue();
            if (BookingStatus.AUTO_ACCEPTED.apiValue().equals(status)) {
                ready = BookingStatus.AUTO_ACCEPTED.apiValue();
            }
            items.add(step(booking, ready, accepted, created, null, CREATED, null, null, accepted == null));
        }
        if (BookingStatus.PROCESSING.apiValue().equals(status) || BookingStatus.COMPLETED.apiValue().equals(status)) {
            items.add(step(booking, BookingStatus.PROCESSING.apiValue(), null,
                    accepted != null ? accepted : created, null,
                    BookingStatus.CONFIRMED.apiValue(), null, null, true));
        }
        if (BookingStatus.COMPLETED.apiValue().equals(status)) {
            items.add(step(booking, BookingStatus.COMPLETED.apiValue(), booking.getCompletedTime(),
                    null, null, BookingStatus.PROCESSING.apiValue(), null, null,
                    booking.getCompletedTime() == null));
        }
        if (BookingStatus.REJECTED.apiValue().equals(status)) {
            items.add(step(booking, BookingStatus.REJECTED.apiValue(), booking.getRejectedTime(),
                    created, null, CREATED, null, reasonOf(booking), booking.getRejectedTime() == null));
        }
        if (BookingStatus.CANCELLED.apiValue().equals(status) || "canceled".equals(status)) {
            items.add(step(booking, BookingStatus.CANCELLED.apiValue(), booking.getUpdatedAt(),
                    accepted != null ? accepted : created, null,
                    accepted != null ? BookingStatus.CONFIRMED.apiValue() : CREATED,
                    null, reasonOf(booking), booking.getUpdatedAt() == null));
        }
        if (BookingStatus.NO_SHOW.apiValue().equals(status)) {
            items.add(step(booking, BookingStatus.NO_SHOW.apiValue(), booking.getUpdatedAt(),
                    accepted != null ? accepted : created, null,
                    BookingStatus.CONFIRMED.apiValue(), null, reasonOf(booking),
                    booking.getUpdatedAt() == null));
        }
        return items;
    }

    private BookingTimelineItem step(Booking booking, String status, OffsetDateTime at, OffsetDateTime previousAt,
                                     OffsetDateTime lastProcessing, String previousStatus, String role, String reason,
                                     boolean missingTime) {
        Integer minutes = null;
        String type = null;
        if (!missingTime && at != null) {
            if (isReady(status) && (previousStatus == null || CREATED.equals(previousStatus)
                    || BookingStatus.PENDING.apiValue().equals(previousStatus))) {
                minutes = minutesBetween(booking.getCreatedAt(), at);
                type = "acceptance";
            } else if (BookingStatus.PROCESSING.apiValue().equals(status)) {
                minutes = minutesBetween(appointmentAt(booking), at);
                type = "vs_appointment";
            } else if (BookingStatus.COMPLETED.apiValue().equals(status)) {
                minutes = lastProcessing == null ? null : minutesBetween(lastProcessing, at);
                type = "execution";
            } else if (isClosed(status)) {
                minutes = previousAt == null ? null : minutesBetween(previousAt, at);
                type = "since_previous";
            }
        }
        return BookingTimelineItem.builder()
                .status(status)
                .at(missingTime ? null : stamp(at))
                .durationMinutes(minutes)
                .durationType(type)
                .changedByRole(role)
                .reason(reason)
                .build();
    }

    private void markLive(Booking booking, List<BookingTimelineItem> items) {
        if (booking == null || items.isEmpty()) {
            return;
        }
        String status = statusOf(booking);
        if (isTerminal(status)) {
            return;
        }
        BookingTimelineItem last = items.get(items.size() - 1);
        OffsetDateTime now = OffsetDateTime.now();
        if (BookingStatus.PENDING.apiValue().equals(status)) {
            last.setLive(true);
            last.setLiveFrom(stamp(booking.getCreatedAt()));
            last.setLiveSigned(false);
            return;
        }
        if (isReady(status)) {
            OffsetDateTime appointment = appointmentAt(booking);
            if (appointment != null && !appointment.isAfter(now)) {
                last.setLive(true);
                last.setLiveFrom(stamp(appointment));
                last.setLiveSigned(true);
            }
            return;
        }
        if (BookingStatus.PROCESSING.apiValue().equals(status)) {
            last.setLive(true);
            last.setLiveFrom(last.getAt());
            last.setLiveSigned(false);
        }
    }

    static Integer minutesBetween(OffsetDateTime from, OffsetDateTime to) {
        if (from == null || to == null) {
            return null;
        }
        return (int) Duration.between(from, to).toMinutes();
    }

    private static OffsetDateTime appointmentAt(Booking booking) {
        Range range = booking == null ? null : booking.getRange();
        return range == null ? null : range.getStart();
    }

    private static boolean isReady(String status) {
        return BookingStatus.CONFIRMED.apiValue().equals(status)
                || BookingStatus.AUTO_ACCEPTED.apiValue().equals(status);
    }

    private static boolean isClosed(String status) {
        return BookingStatus.REJECTED.apiValue().equals(status)
                || BookingStatus.CANCELLED.apiValue().equals(status)
                || "canceled".equals(status)
                || BookingStatus.NO_SHOW.apiValue().equals(status);
    }

    private static boolean isTerminal(String status) {
        return BookingStatus.COMPLETED.apiValue().equals(status) || isClosed(status);
    }

    private static String statusOf(Booking booking) {
        return booking == null ? "" : statusOf(booking.getStatus());
    }

    private static String statusOf(String status) {
        return status == null ? "" : status.trim().toLowerCase();
    }

    private static String reasonOf(Booking booking) {
        if (booking == null) {
            return null;
        }
        if (booking.getCancelNote() != null && !booking.getCancelNote().isBlank()) {
            return booking.getCancelNote();
        }
        return booking.getCancelReasonCode();
    }

    private static String roleOf(BookingActor actor) {
        if (actor == null || actor.role() == null || actor.role().isBlank()) {
            return BookingActor.SYSTEM;
        }
        return actor.role();
    }

    private static String stamp(OffsetDateTime time) {
        return time == null ? null : STAMP.format(time);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim().toLowerCase();
    }

    private static String clip(String value, int max) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }
}
