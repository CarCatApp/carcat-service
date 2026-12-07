package com.carland.carland_service.service.impl;

import com.carland.carland_service.dto.request.CalendarRequest;
import com.carland.carland_service.dto.response.CalendarResponse;
import com.carland.carland_service.dto.response.RangeResponse;
import com.carland.carland_service.entity.BookingStaff;
import com.carland.carland_service.entity.Branch;
import com.carland.carland_service.entity.Calendar;
import com.carland.carland_service.entity.Range;
import com.carland.carland_service.enums.BookingMode;
import com.carland.carland_service.enums.BookingStatus;
import com.carland.carland_service.enums.CalendarStatus;
import com.carland.carland_service.enums.MessagesLangValues;
import com.carland.carland_service.enums.RangeStatus;
import com.carland.carland_service.exceptions.AlreadyExistsException;
import com.carland.carland_service.exceptions.InvalidStatusException;
import com.carland.carland_service.exceptions.MissingFieldException;
import com.carland.carland_service.exceptions.ResourceNotFoundException;
import com.carland.carland_service.repository.BookingRepository;
import com.carland.carland_service.repository.BranchRepository;
import com.carland.carland_service.repository.CalendarRepository;
import com.carland.carland_service.service.BookingStaffAccess;
import com.carland.carland_service.service.CalendarService;
import com.carland.carland_service.service.SlotOffer;
import lombok.RequiredArgsConstructor;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class CalendarServiceImpl implements CalendarService {

    private final CalendarRepository calendarRepository;
    private final BranchRepository branchRepository;
    private final BookingRepository bookingRepository;
    private final BookingStaffAccess bookingStaffAccess;
    private final Helper helper;

    @Override
    @Transactional
    public CalendarResponse createCalendar(CalendarRequest calendarRequest, String phoneNumber,
                                           String userIdHeader, String timezone, String acceptLanguage) {

        if (phoneNumber == null || userIdHeader == null || calendarRequest.getDay() == null ||
                calendarRequest.getStart() == null || calendarRequest.getEnd() == null ||
                calendarRequest.getRangeMinutes() == null || calendarRequest.getServiceCategory() == null ||
                calendarRequest.getWorkerCount() == null || calendarRequest.getBranchId() == null) {
            throw new MissingFieldException(MessagesLangValues.MISSING_BODY.getMessageByLang(acceptLanguage));
        }

        BookingStaff staff = bookingStaffAccess.requireActive(Long.valueOf(userIdHeader), acceptLanguage);
        Branch branch = bookingStaffAccess.requireWritableBranch(
                staff, calendarRequest.getBranchId(), acceptLanguage);

        if (calendarRequest.getRangeMinutes() <= 0) {
            throw new MissingFieldException(MessagesLangValues.INVALID_RANGE_MINUTES.getMessageByLang(acceptLanguage));
        }

        String bookingMode = BookingMode.normalizeOrDefault(calendarRequest.getBookingMode());
        if (bookingMode == null) {
            throw new MissingFieldException(MessagesLangValues.MISSING_BODY.getMessageByLang(acceptLanguage));
        }
        String serviceKey = calendarRequest.getServiceKey() == null || calendarRequest.getServiceKey().isBlank()
                ? "*"
                : calendarRequest.getServiceKey().trim();

        LocalDate todayLocal = LocalDate.now(ZoneId.of(timezone));
        LocalTime nowLocal = LocalTime.now(ZoneId.of(timezone));

        if (calendarRequest.getDay().isBefore(todayLocal)) {
            throw new InvalidStatusException(MessagesLangValues.PAST_DATE_NOT_ALLOWED.getMessageByLang(acceptLanguage));
        }
        if (calendarRequest.getDay().isEqual(todayLocal) && calendarRequest.getStart().isBefore(nowLocal)) {
            throw new InvalidStatusException(MessagesLangValues.START_TIME_ALREADY_PASSED.getMessageByLang(acceptLanguage));
        }
        if (!calendarRequest.getStart().isBefore(calendarRequest.getEnd())) {
            throw new MissingFieldException(MessagesLangValues.START_AFTER_END.getMessageByLang(acceptLanguage));
        }

        OffsetDateTime startUtc = helper.getUtcTimeFromDayAndTimeAndTimeZone(calendarRequest.getDay(),
                calendarRequest.getStart(), timezone);
        OffsetDateTime endUtc = helper.getUtcTimeFromDayAndTimeAndTimeZone(
                calendarRequest.getDay(), calendarRequest.getEnd(), timezone);
        LocalDate utcDay = helper.getUtcDayFromUtcTime(startUtc);

        Calendar existingCalendar = calendarRepository.findByDayAndServiceCategoryAndBranch(
                utcDay, calendarRequest.getServiceCategory(), branch);
        if (existingCalendar != null) {
            throw new AlreadyExistsException(MessagesLangValues.CALENDAR_ALREADY_EXISTS.getMessageByLang(acceptLanguage));
        }

        List<Range> rangeList = createRangeList(
                calendarRequest.getDay(),
                calendarRequest.getStart(),
                calendarRequest.getEnd(),
                calendarRequest.getRangeMinutes(),
                timezone,
                calendarRequest.getWorkerCount(),
                bookingMode,
                serviceKey
        );

        Calendar calendar = Calendar.builder()
                .day(utcDay)
                .start(startUtc)
                .end(endUtc)
                .branch(branch)
                .timeRanges(rangeList)
                .rangeMinutes(calendarRequest.getRangeMinutes())
                .status(CalendarStatus.ACTIVE.name())
                .serviceCategory(calendarRequest.getServiceCategory())
                .build();
        rangeList.forEach(range -> range.setCalendar(calendar));
        calendarRepository.save(calendar);

        return CalendarResponse.builder()
                .calendarId(calendar.getCalendarId())
                .branchId(branch.getId())
                .bookingMode(bookingMode)
                .serviceKey(serviceKey)
                .timeRanges(mapToRangeResponseList(rangeList, timezone, acceptLanguage))
                .message(MessagesLangValues.SUCCESS.getMessageByLang(acceptLanguage))
                .build();
    }

    @Override
    public CalendarResponse getCalendarByBranchId(CalendarRequest request, String role, String phoneNumber,
                                                  String userIdHeader, String timezone, String acceptLanguage) {
        if (request == null || request.getDay() == null || request.getServiceCategory() == null || role == null ||
                phoneNumber == null || userIdHeader == null || request.getBranchId() == null) {
            throw new MissingFieldException(MessagesLangValues.MISSING_BODY.getMessageByLang(acceptLanguage));
        }

        Branch branch = branchRepository.findById(request.getBranchId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        MessagesLangValues.AUTO_SERVICE_NOT_FOUND.getMessageByLang(acceptLanguage)));

        Calendar calendar = calendarRepository.findByDayAndServiceCategoryAndBranch(
                request.getDay(), request.getServiceCategory(), branch);
        if (calendar == null || CalendarStatus.HIDDEN.name().equals(calendar.getStatus())) {
            throw new ResourceNotFoundException(MessagesLangValues.CALENDAR_NOT_FOUND.getMessageByLang(acceptLanguage));
        }
        List<Range> stored = calendar.getTimeRanges() == null ? List.of() : calendar.getTimeRanges();
        List<Range> visible = stored.stream()
                .filter(range -> !SlotOffer.hidden(range))
                .toList();
        if (!stored.isEmpty() && visible.isEmpty()) {
            throw new ResourceNotFoundException(MessagesLangValues.CALENDAR_NOT_FOUND.getMessageByLang(acceptLanguage));
        }

        return CalendarResponse.builder()
                .calendarId(calendar.getCalendarId())
                .branchId(branch.getId())
                .bookingMode(firstMode(visible))
                .serviceKey(firstServiceKey(visible))
                .timeRanges(mapToRangeResponseList(visible, timezone, acceptLanguage))
                .message(MessagesLangValues.SUCCESS.getMessageByLang(acceptLanguage))
                .build();
    }

    private List<RangeResponse> mapToRangeResponseList(List<Range> rangeList, String timezone, String acceptLanguage) {
        return mapToRangeResponseList(rangeList, timezone, acceptLanguage, null);
    }

    private List<RangeResponse> mapToRangeResponseList(List<Range> rangeList, String timezone, String acceptLanguage,
                                                       @Nullable OffsetDateTime cutoffUtc) {
        List<Range> visible = rangeList.stream()
                .sorted(Comparator.comparing(Range::getStart))
                .filter(range -> cutoffUtc == null || range.getStart().isAfter(cutoffUtc))
                .toList();
        Map<Long, Long> bookedByRange = occupyingCounts(visible);
        return visible.stream()
                .map(range -> toRangeResponse(range, timezone, acceptLanguage, bookedByRange))
                .toList();
    }

    private Map<Long, Long> occupyingCounts(List<Range> ranges) {
        List<Long> ids = ranges.stream()
                .map(Range::getRangeId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, Long> out = new HashMap<>();
        for (Object[] row : bookingRepository.countGroupedByRangeIdAndStatusIn(
                ids, BookingStatus.occupyingCapacity())) {
            if (row == null || row[0] == null) {
                continue;
            }
            out.put((Long) row[0], row[1] == null ? 0L : ((Number) row[1]).longValue());
        }
        return out;
    }

    private List<Range> createRangeList(LocalDate day, LocalTime start, LocalTime end, Integer rangeMinutes,
                                        String timezone, Integer workerCount, String bookingMode, String serviceKey) {
        List<Range> ranges = new ArrayList<>();
        OffsetDateTime currentStartUtc = helper.getUtcTimeFromDayAndTimeAndTimeZone(day, start, timezone);
        OffsetDateTime endUtc = helper.getUtcTimeFromDayAndTimeAndTimeZone(day, end, timezone);

        while (currentStartUtc.isBefore(endUtc)) {
            OffsetDateTime currentEndUtc = currentStartUtc.plusMinutes(rangeMinutes);
            if (currentEndUtc.isAfter(endUtc)) {
                currentEndUtc = endUtc;
            }
            ranges.add(Range.builder()
                    .start(currentStartUtc)
                    .end(currentEndUtc)
                    .workerCount(workerCount)
                    .status(RangeStatus.AVAILABLE.name())
                    .bookingMode(bookingMode)
                    .serviceKey(serviceKey)
                    .build());
            if (currentEndUtc.equals(endUtc)) {
                break;
            }
            currentStartUtc = currentEndUtc;
        }
        return ranges;
    }

    private RangeResponse toRangeResponse(Range range, String timezone, String acceptLanguage,
                                          Map<Long, Long> bookedByRange) {
        int appointmentCount = range.getAppointments() == null ? 0 : range.getAppointments().size();
        long bookingCount = range.getRangeId() == null
                ? 0
                : bookedByRange.getOrDefault(range.getRangeId(), 0L);
        int workerCount = range.getWorkerCount() == null ? 0 : range.getWorkerCount();
        int remaining = Math.max(0, workerCount - appointmentCount - (int) bookingCount);
        boolean available = RangeStatus.AVAILABLE.name().equals(range.getStatus());
        return RangeResponse.builder()
                .rangeId(range.getRangeId())
                .slotId(range.getRangeId())
                .start(helper.getLocalTimeFromUtcUseTZ(range.getStart(), timezone))
                .end(helper.getLocalTimeFromUtcUseTZ(range.getEnd(), timezone))
                .status(range.getStatus())
                .message(MessagesLangValues.SUCCESS.getMessageByLang(acceptLanguage))
                .freeCount(remaining)
                .capacity(workerCount)
                .remaining(remaining)
                .bookable(available && remaining > 0)
                .bookingMode(range.getBookingMode() == null ? BookingMode.INSTANT.apiValue() : range.getBookingMode())
                .serviceKey(range.getServiceKey() == null ? "*" : range.getServiceKey())
                .build();
    }

    private static String firstMode(List<Range> ranges) {
        if (ranges == null || ranges.isEmpty()) {
            return BookingMode.INSTANT.apiValue();
        }
        String mode = ranges.get(0).getBookingMode();
        return mode == null ? BookingMode.INSTANT.apiValue() : mode;
    }

    private static String firstServiceKey(List<Range> ranges) {
        if (ranges == null || ranges.isEmpty()) {
            return "*";
        }
        String key = ranges.get(0).getServiceKey();
        return key == null || key.isBlank() ? "*" : key;
    }
}
