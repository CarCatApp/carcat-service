package com.carland.carland_service.service;

import com.carland.carland_service.dto.booking.BookingInboxResponse;
import com.carland.carland_service.dto.booking.BookingView;
import com.carland.carland_service.dto.booking.StaffBookingFeedbackPage;
import com.carland.carland_service.entity.Brand;
import com.carland.carland_service.entity.Booking;
import com.carland.carland_service.entity.BookingFeedback;
import com.carland.carland_service.entity.Car;
import com.carland.carland_service.entity.Color;
import com.carland.carland_service.entity.CommissionCustomerStatus;
import com.carland.carland_service.entity.BookingItem;
import com.carland.carland_service.entity.BookingStaff;
import com.carland.carland_service.entity.Branch;
import com.carland.carland_service.entity.Calendar;
import com.carland.carland_service.entity.Partner;
import com.carland.carland_service.service.commission.CommissionLedgerService;
import com.carland.carland_service.entity.Range;
import com.carland.carland_service.enums.BookingStaffRole;
import com.carland.carland_service.exceptions.ConflictException;
import com.carland.carland_service.exceptions.ForbiddenException;
import com.carland.carland_service.repository.BrandRepository;
import com.carland.carland_service.repository.BookingIndividualLineRepository;
import com.carland.carland_service.repository.BookingInspectionRepository;
import com.carland.carland_service.repository.BookingItemRepository;
import com.carland.carland_service.dto.booking.BookingRejectRequest;
import com.carland.carland_service.dto.request.StaffCompleteRequest;
import com.carland.carland_service.repository.BookingRepository;
import com.carland.carland_service.repository.CarRepository;
import com.carland.carland_service.repository.ColorRepository;
import com.carland.carland_service.repository.CommissionCustomerStatusRepository;
import com.carland.carland_service.repository.CustomerRepository;
import com.carland.carland_service.repository.RangeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StaffBookingServiceTest {

    @Mock BookingStaffAccess bookingStaffAccess;
    @Mock BookingRepository bookingRepository;
    @Mock BookingItemRepository bookingItemRepository;
    @Mock BookingIndividualLineRepository individualLineRepository;
    @Mock BookingInspectionRepository inspectionRepository;
    @Mock RangeRepository rangeRepository;
    @Mock BookingCapacityService bookingCapacityService;
    @Mock CustomerRepository customerRepository;
    @Mock CarRepository carRepository;
    @Mock ColorRepository colorRepository;
    @Mock BookingStaffNoteService bookingStaffNoteService;
    @Mock BrandRepository brandRepository;
    @Mock BookingPushService bookingPushService;
    @Mock BookingCompletionService bookingCompletionService;
    @Mock StaffBookingLiveService staffBookingLiveService;
    @Mock CommissionLedgerService commissionLedgerService;
    @Mock BookingPaidAmountService bookingPaidAmountService;
    @Mock CommissionCustomerStatusRepository commissionCustomerStatusRepository;
    @Mock BookingFeedbackService bookingFeedbackService;
    @Mock BookingAuditService bookingAuditService;

    StaffBookingService service;
    BookingStaff staff;
    Branch branch;
    Booking booking;

    @BeforeEach
    void setUp() {
        service = new StaffBookingService(
                bookingStaffAccess, bookingRepository, bookingItemRepository,
                individualLineRepository, inspectionRepository, rangeRepository, bookingCapacityService,
                customerRepository, carRepository, colorRepository, bookingStaffNoteService, brandRepository, bookingPushService,
                bookingCompletionService, staffBookingLiveService, commissionLedgerService,
                bookingPaidAmountService, commissionCustomerStatusRepository, bookingFeedbackService,
                bookingAuditService);
        Partner hyper = Partner.builder().id(1L).name("Hyper").active(true).build();
        branch = Branch.builder().id(7L).name("Xeqani").active(true).partner(hyper).build();
        staff = BookingStaff.builder()
                .userId(9L)
                .role(BookingStaffRole.PARTNER_ADMIN.name())
                .status("ACTIVE")
                .partner(hyper)
                .build();
        Calendar calendar = Calendar.builder().day(LocalDate.of(2026, 10, 26)).branch(branch).build();
        Range range = Range.builder()
                .rangeId(105L)
                .start(OffsetDateTime.parse("2026-10-26T05:00:00Z"))
                .end(OffsetDateTime.parse("2026-10-26T05:30:00Z"))
                .bookingMode("approval")
                .workerCount(2)
                .calendar(calendar)
                .build();
        booking = Booking.builder()
                .id(1L)
                .ref("CC-959345")
                .status("pending")
                .branch(branch)
                .range(range)
                .priceMin(12900)
                .priceMax(12900)
                .currency("AZN")
                .createdAt(OffsetDateTime.parse("2026-11-02T02:16:30Z"))
                .build();
    }

    @Test
    void inboxReturnsPending() {
        when(bookingStaffAccess.requireActive(9L, "az")).thenReturn(staff);
        when(bookingStaffAccess.requireWritableBranch(staff, 7L, "az")).thenReturn(branch);
        stubInbox(List.of(booking));
        when(bookingItemRepository.findByBooking_IdIn(List.of(1L))).thenReturn(List.of(
                BookingItem.builder().booking(booking).serviceKey("pkg:hyper-extra").build()));

        BookingInboxResponse out = service.inbox(9L, false, "pending", 7L, 1, 20, "Asia/Baku", "az");

        assertEquals(1, out.getItems().size());
        assertEquals("CC-959345", out.getItems().get(0).getRef());
        assertEquals("pkg:hyper-extra", out.getItems().get(0).getServiceKeys().get(0));
        assertEquals("2026-11-02T02:16:30Z", out.getItems().get(0).getCreatedAt());
        assertNull(out.getItems().get(0).getCar());
        assertEquals("-", out.getItems().get(0).getCustomerStatus());
        assertEquals(Boolean.TRUE, out.getItems().get(0).getPartnerUiOpenClosedState());
    }

    @Test
    void partnerUiOpenClosedStateFollowsTabAndDay() {
        LocalDate today = LocalDate.of(2026, 12, 28);
        LocalDate yesterday = today.minusDays(1);
        LocalDate tomorrow = today.plusDays(1);

        assertTrue(StaffBookingService.partnerUiOpenClosedState("pending", tomorrow, today));
        assertTrue(StaffBookingService.partnerUiOpenClosedState("pending", yesterday, today));

        assertTrue(StaffBookingService.partnerUiOpenClosedState("confirmed", yesterday, today));
        assertTrue(StaffBookingService.partnerUiOpenClosedState("confirmed", today, today));
        assertFalse(StaffBookingService.partnerUiOpenClosedState("confirmed", tomorrow, today));
        assertTrue(StaffBookingService.partnerUiOpenClosedState("auto_accepted", today, today));
        assertFalse(StaffBookingService.partnerUiOpenClosedState("auto_accepted", tomorrow, today));

        assertFalse(StaffBookingService.partnerUiOpenClosedState("processing", yesterday, today));
        assertTrue(StaffBookingService.partnerUiOpenClosedState("processing", today, today));
        assertFalse(StaffBookingService.partnerUiOpenClosedState("processing", tomorrow, today));

        assertTrue(StaffBookingService.partnerUiOpenClosedState("completed", tomorrow, today));
        assertTrue(StaffBookingService.partnerUiOpenClosedState("rejected", yesterday, today));
        assertTrue(StaffBookingService.partnerUiOpenClosedState("cancelled", tomorrow, today));
        assertTrue(StaffBookingService.partnerUiOpenClosedState("no_show", yesterday, today));
    }

    @Test
    void inboxSetsPartnerUiOpenClosedStateFromBookingDay() {
        LocalDate today = LocalDate.now(StaffSlotWindows.ZONE);
        Booking readyToday = bookingOnDay(2L, "confirmed", today);
        Booking readyTomorrow = bookingOnDay(3L, "confirmed", today.plusDays(1));
        Booking busyYesterday = bookingOnDay(4L, "processing", today.minusDays(1));
        Booking busyToday = bookingOnDay(5L, "processing", today);
        when(bookingStaffAccess.requireActive(9L, "az")).thenReturn(staff);
        when(bookingStaffAccess.requireWritableBranch(staff, 7L, "az")).thenReturn(branch);
        stubInbox(List.of(readyToday, readyTomorrow, busyYesterday, busyToday));
        when(bookingItemRepository.findByBooking_IdIn(any())).thenReturn(List.of());

        BookingInboxResponse out = service.inbox(9L, false, "board", 7L, 1, 20, "Asia/Baku", "az");

        assertEquals(Boolean.TRUE, stateOf(out, 2L));
        assertEquals(Boolean.FALSE, stateOf(out, 3L));
        assertEquals(Boolean.FALSE, stateOf(out, 4L));
        assertEquals(Boolean.TRUE, stateOf(out, 5L));
    }

    @Test
    void inboxReadsCurrentCustomerStatusByVin() {
        booking.setVin(" lgxch4c07s2115197 ");
        when(bookingStaffAccess.requireActive(9L, "az")).thenReturn(staff);
        when(bookingStaffAccess.requireWritableBranch(staff, 7L, "az")).thenReturn(branch);
        stubInbox(List.of(booking));
        when(bookingItemRepository.findByBooking_IdIn(List.of(1L))).thenReturn(List.of());
        when(commissionCustomerStatusRepository.findByVinIn(List.of("LGXCH4C07S2115197"))).thenReturn(
                List.of(CommissionCustomerStatus.builder().vin("LGXCH4C07S2115197").status("old").build()),
                List.of(CommissionCustomerStatus.builder().vin("LGXCH4C07S2115197").status("new").build()),
                List.of(CommissionCustomerStatus.builder().vin("LGXCH4C07S2115197").status("maybe").build()));

        assertEquals("old", service.inbox(9L, false, "pending", 7L, 1, 20, "Asia/Baku", "az")
                .getItems().get(0).getCustomerStatus());
        assertEquals("new", service.inbox(9L, false, "pending", 7L, 1, 20, "Asia/Baku", "az")
                .getItems().get(0).getCustomerStatus());
        assertEquals("-", service.inbox(9L, false, "pending", 7L, 1, 20, "Asia/Baku", "az")
                .getItems().get(0).getCustomerStatus());
    }

    @Test
    void inboxAsksForAppointmentDayOrder() {
        Calendar older = Calendar.builder().day(LocalDate.of(2026, 10, 20)).branch(branch).build();
        Range afternoon = Range.builder()
                .rangeId(200L)
                .start(OffsetDateTime.parse("2026-10-26T10:00:00Z"))
                .end(OffsetDateTime.parse("2026-10-26T10:30:00Z"))
                .calendar(booking.getRange().getCalendar())
                .build();
        Range morning = Range.builder()
                .rangeId(201L)
                .start(OffsetDateTime.parse("2026-10-20T06:00:00Z"))
                .end(OffsetDateTime.parse("2026-10-20T06:30:00Z"))
                .calendar(older)
                .build();
        Booking laterSameDay = Booking.builder()
                .id(2L)
                .ref("CC-2")
                .status("completed")
                .branch(branch)
                .range(afternoon)
                .currency("AZN")
                .build();
        Booking olderDay = Booking.builder()
                .id(3L)
                .ref("CC-3")
                .status("completed")
                .branch(branch)
                .range(morning)
                .currency("AZN")
                .build();
        when(bookingStaffAccess.requireActive(9L, "az")).thenReturn(staff);
        when(bookingStaffAccess.requireWritableBranch(staff, 7L, "az")).thenReturn(branch);
        when(bookingRepository.findByBranch_IdAndStatusInOrderByCreatedAtDesc(eq(7L), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(laterSameDay, booking, olderDay)));
        when(bookingItemRepository.findByBooking_IdIn(any())).thenReturn(List.of());

        BookingInboxResponse out = service.inbox(9L, false, "board", 7L, 1, 20, "Asia/Baku", "az");

        assertEquals(List.of(3L, 1L, 2L), out.getItems().stream().map(BookingView::getBookingId).toList());
        assertEquals("2026-10-20", out.getItems().get(0).getDay());
        assertEquals("10:00", out.getItems().get(0).getStart());
        assertEquals("09:00", out.getItems().get(1).getStart());
        assertEquals("14:00", out.getItems().get(2).getStart());
    }

    @Test
    void headAdminPagesEveryActiveBranchByDay() {
        staff.setRole(BookingStaffRole.HEAD_ADMIN.name());
        when(bookingStaffAccess.requireActive(9L, "az")).thenReturn(staff);
        Booking confirmed = Booking.builder().id(2L).ref("CC-2").status("confirmed").branch(branch)
                .range(booking.getRange()).currency("AZN").build();
        Booking completed = Booking.builder().id(3L).ref("CC-3").status("completed").branch(branch)
                .range(booking.getRange()).currency("AZN").build();
        Booking rejected = Booking.builder().id(4L).ref("CC-4").status("no_show").branch(branch)
                .range(booking.getRange()).currency("AZN").build();
        when(bookingRepository.findHeadByDayAsc(any(), any(), any(), any(), any(), any(), any(), any(), any(Pageable.class)))
                .thenAnswer(invocation -> {
                    Pageable pageable = invocation.getArgument(8);
                    assertEquals(5000, pageable.getPageSize());
                    return new PageImpl<>(List.of(booking, confirmed, completed, rejected), pageable, 4);
                });
        when(bookingItemRepository.findByBooking_IdIn(List.of(1L))).thenReturn(List.of());

        BookingInboxResponse out = service.inbox(9L, false, "pending", null, 1, 20, "Asia/Baku", "az");

        assertEquals(1L, out.getPending());
        assertEquals(1L, out.getConfirmed());
        assertEquals(1L, out.getCompleted());
        assertEquals(1L, out.getRejected());
        assertEquals(1, out.getItems().size());
        assertEquals(1L, out.getItems().get(0).getBookingId());
        assertEquals(1, out.getTotalPages());
        assertEquals(20, out.getPageSize());
        verify(bookingStaffAccess, never()).requireWritableBranch(any(), any(), any());
        verify(bookingRepository, never()).findHeadByDayDesc(any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void partnerAdminInboxWithoutBranchUsesPartner() {
        when(bookingStaffAccess.requireActive(9L, "az")).thenReturn(staff);
        when(bookingRepository.findByBranch_Partner_IdAndStatusInOrderByCreatedAtDesc(eq(1L), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(booking)));
        when(bookingItemRepository.findByBooking_IdIn(List.of(1L))).thenReturn(List.of());

        BookingInboxResponse out = service.inbox(9L, false, "board", null, 1, 200, "Asia/Baku", "az");

        assertEquals(1, out.getItems().size());
        assertEquals(7L, out.getItems().get(0).getBranchId());
        assertEquals("Xeqani", out.getItems().get(0).getBranchName());
        verify(bookingStaffAccess, never()).requireWritableBranch(any(), any(), any());
        verify(bookingRepository, never()).findByBranch_IdAndStatusInOrderByCreatedAtDesc(any(), any(), any());
    }

    @Test
    void inboxCarIsTheStoredRow() {
        booking.setCarId(15L);
        Car car = Car.builder()
                .carId(15L)
                .brand("Mercedes")
                .model("G 65 AMG")
                .plateNumber("77 LL 999")
                .vin("VIN1")
                .bodyType("SUV")
                .engineType("Petrol (Gasoline)")
                .modelYear(2023)
                .engineVolume(4500)
                .mileage(230300L)
                .build();
        when(bookingStaffAccess.requireActive(9L, "az")).thenReturn(staff);
        when(bookingStaffAccess.requireWritableBranch(staff, 7L, "az")).thenReturn(branch);
        stubInbox(List.of(booking));
        when(bookingItemRepository.findByBooking_IdIn(List.of(1L))).thenReturn(List.of());
        when(carRepository.findByCarIdIn(any())).thenReturn(List.of(car));
        when(brandRepository.findAllByBrandNameIgnoreCase("Mercedes")).thenReturn(List.of(
                Brand.builder().brandId(42L).brandName("Mercedes").status("ACTIVE").isnew(".").build()));

        BookingInboxResponse out = service.inbox(9L, false, "pending", 7L, 1, 20, "Asia/Baku", "az");

        assertEquals(42L, out.getItems().get(0).getCar().getBrandId());
        assertEquals("SUV", out.getItems().get(0).getCar().getBodyType());
        assertEquals("Petrol (Gasoline)", out.getItems().get(0).getCar().getEngineType());
        assertEquals(2023, out.getItems().get(0).getCar().getModelYear());
        assertEquals(4500, out.getItems().get(0).getCar().getEngineVolume());
        assertEquals(230300L, out.getItems().get(0).getCar().getMileage());
        assertNull(out.getItems().get(0).getCar().getColor());
    }

    @Test
    void inboxHoverPrefersBookingVehicleSnap() {
        booking.setCarId(15L);
        booking.setCarBrand("Toyota");
        booking.setCarModel("Camry");
        booking.setCarColor("Yaşıl");
        booking.setCarBodyType("Sedan");
        booking.setCarEngineType("Hybrid");
        booking.setCarModelYear(2019);
        booking.setCarEngineVolume(2500);
        booking.setCarMileage(20000L);
        Car car = Car.builder()
                .carId(15L)
                .brand("Mercedes")
                .model("G 65 AMG")
                .plateNumber("77 LL 999")
                .vin("VIN1")
                .bodyType("SUV")
                .engineType("Petrol (Gasoline)")
                .modelYear(2023)
                .engineVolume(4500)
                .mileage(22000L)
                .colorId(3L)
                .build();
        when(bookingStaffAccess.requireActive(9L, "az")).thenReturn(staff);
        when(bookingStaffAccess.requireWritableBranch(staff, 7L, "az")).thenReturn(branch);
        stubInbox(List.of(booking));
        when(bookingItemRepository.findByBooking_IdIn(List.of(1L))).thenReturn(List.of());
        when(carRepository.findByCarIdIn(any())).thenReturn(List.of(car));
        when(brandRepository.findAllByBrandNameIgnoreCase("Toyota")).thenReturn(List.of(
                Brand.builder().brandId(7L).brandName("Toyota").status("ACTIVE").isnew(".").build()));

        BookingInboxResponse out = service.inbox(9L, false, "pending", 7L, 1, 20, "Asia/Baku", "az");

        assertEquals("Toyota", out.getItems().get(0).getCarBrand());
        assertEquals("Camry", out.getItems().get(0).getCarModel());
        assertEquals("77 LL 999", out.getItems().get(0).getPlateNumber());
        assertEquals(7L, out.getItems().get(0).getCar().getBrandId());
        assertEquals("Toyota", out.getItems().get(0).getCar().getBrand());
        assertEquals("Camry", out.getItems().get(0).getCar().getModel());
        assertEquals("Yaşıl", out.getItems().get(0).getCar().getColor());
        assertEquals("Sedan", out.getItems().get(0).getCar().getBodyType());
        assertEquals("Hybrid", out.getItems().get(0).getCar().getEngineType());
        assertEquals(2019, out.getItems().get(0).getCar().getModelYear());
        assertEquals(2500, out.getItems().get(0).getCar().getEngineVolume());
        assertEquals(20000L, out.getItems().get(0).getCar().getMileage());
        verifyNoInteractions(colorRepository);
    }

    @Test
    void inboxSnapIgnoresLaterLiveCarEditsEvenWhenSnapFieldBlank() {
        booking.setCarId(15L);
        booking.setCarBrand("Toyota");
        booking.setCarModel("Camry");
        booking.setCarColor(null);
        booking.setCarBodyType("Sedan");
        booking.setCarEngineType("Hybrid");
        booking.setCarModelYear(2019);
        booking.setCarEngineVolume(2500);
        booking.setCarMileage(20000L);
        Car car = Car.builder()
                .carId(15L)
                .brand("Mercedes")
                .model("G 65 AMG")
                .plateNumber("77 LL 999")
                .vin("VIN1")
                .bodyType("SUV")
                .engineType("Petrol (Gasoline)")
                .modelYear(2023)
                .engineVolume(4500)
                .mileage(99000L)
                .colorId(3L)
                .build();
        when(bookingStaffAccess.requireActive(9L, "az")).thenReturn(staff);
        when(bookingStaffAccess.requireWritableBranch(staff, 7L, "az")).thenReturn(branch);
        stubInbox(List.of(booking));
        when(bookingItemRepository.findByBooking_IdIn(List.of(1L))).thenReturn(List.of());
        when(carRepository.findByCarIdIn(any())).thenReturn(List.of(car));
        when(brandRepository.findAllByBrandNameIgnoreCase("Toyota")).thenReturn(List.of(
                Brand.builder().brandId(7L).brandName("Toyota").status("ACTIVE").isnew(".").build()));

        BookingInboxResponse out = service.inbox(9L, false, "pending", 7L, 1, 20, "Asia/Baku", "az");

        assertEquals("Toyota", out.getItems().get(0).getCarBrand());
        assertEquals("Camry", out.getItems().get(0).getCar().getModel());
        assertNull(out.getItems().get(0).getCar().getColor());
        assertEquals(20000L, out.getItems().get(0).getCar().getMileage());
        verifyNoInteractions(colorRepository);
    }

    @Test
    void inboxCarIncludesLocalizedColor() {
        booking.setCarId(15L);
        Car car = Car.builder()
                .carId(15L)
                .brand("Mercedes")
                .model("G 65 AMG")
                .colorId(3L)
                .build();
        when(bookingStaffAccess.requireActive(9L, "az")).thenReturn(staff);
        when(bookingStaffAccess.requireWritableBranch(staff, 7L, "az")).thenReturn(branch);
        stubInbox(List.of(booking));
        when(bookingItemRepository.findByBooking_IdIn(List.of(1L))).thenReturn(List.of());
        when(carRepository.findByCarIdIn(any())).thenReturn(List.of(car));
        when(brandRepository.findAllByBrandNameIgnoreCase("Mercedes")).thenReturn(List.of());
        when(colorRepository.findByColorIdIn(any())).thenReturn(List.of(Color.builder()
                .colorId(3L)
                .color("Green")
                .az("Yaşıl")
                .ru("Зелёный")
                .build()));

        BookingInboxResponse out = service.inbox(9L, false, "pending", 7L, 1, 20, "Asia/Baku", "az");

        assertEquals("Yaşıl", out.getItems().get(0).getCar().getColor());
    }

    @Test
    void acceptConfirmsPending() {
        when(bookingStaffAccess.requireActive(9L, "az")).thenReturn(staff);
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));
        when(bookingStaffAccess.requireWritableBranch(staff, 7L, "az")).thenReturn(branch);
        when(rangeRepository.lockByRangeId(105L)).thenReturn(Optional.of(booking.getRange()));
        when(bookingItemRepository.findByBooking_IdOrderByIdAsc(1L)).thenReturn(List.of(
                BookingItem.builder().booking(booking).serviceKey("pkg:hyper-extra").build()));

        BookingView out = service.accept(9L, false, 1L, "Asia/Baku", "az");

        assertEquals("confirmed", out.getStatus());
        assertEquals("confirmed", booking.getStatus());
        assertNotNull(booking.getAcceptedTime());
        assertNotNull(out.getAcceptedTime());
        assertNull(booking.getCompletedTime());
        assertNull(booking.getRejectedTime());
        verify(bookingStaffAccess).requireWritableBranch(staff, 7L, "az");
        verify(bookingCapacityService).closePendingWhenFull(booking.getRange());
        verify(bookingPushService).accepted(booking);
        verify(bookingPushService, never()).rejected(any());
    }

    @Test
    void acceptKeepsConfirmedWhenPushFails() {
        when(bookingStaffAccess.requireActive(9L, "az")).thenReturn(staff);
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));
        when(bookingStaffAccess.requireWritableBranch(staff, 7L, "az")).thenReturn(branch);
        when(rangeRepository.lockByRangeId(105L)).thenReturn(Optional.of(booking.getRange()));
        when(bookingItemRepository.findByBooking_IdOrderByIdAsc(1L)).thenReturn(List.of());
        doThrow(new RuntimeException("fcm")).when(bookingPushService).accepted(booking);

        BookingView out = service.accept(9L, false, 1L, "Asia/Baku", "az");

        assertEquals("confirmed", out.getStatus());
        assertEquals("confirmed", booking.getStatus());
    }

    @Test
    void acceptNonPendingConflicts() {
        booking.setStatus("confirmed");
        when(bookingStaffAccess.requireActive(9L, "az")).thenReturn(staff);
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));
        when(bookingStaffAccess.requireWritableBranch(staff, 7L, "az")).thenReturn(branch);

        assertThrows(ConflictException.class, () -> service.accept(9L, false, 1L, "Asia/Baku", "az"));
        verify(bookingPushService, never()).accepted(any());
    }

    @Test
    void acceptIsRefusedWhenAcceptedBookingsFillTheRange() {
        when(bookingStaffAccess.requireActive(9L, "az")).thenReturn(staff);
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));
        when(bookingStaffAccess.requireWritableBranch(staff, 7L, "az")).thenReturn(branch);
        when(rangeRepository.lockByRangeId(105L)).thenReturn(Optional.of(booking.getRange()));
        doThrow(new ConflictException("Yerlər dolduğu üçün rezervasiyanızı qəbul edə bilmədik."))
                .when(bookingCapacityService).requirePlace(any(), any());

        assertThrows(ConflictException.class, () -> service.accept(9L, false, 1L, "Asia/Baku", "az"));
        assertEquals("pending", booking.getStatus());
        assertNull(booking.getAcceptedTime());
        verify(bookingPushService, never()).accepted(any());
    }

    @Test
    void rejectStoresTheManualReasonOnTheBooking() {
        when(bookingStaffAccess.requireActive(9L, "az")).thenReturn(staff);
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));
        when(bookingStaffAccess.requireWritableBranch(staff, 7L, "az")).thenReturn(branch);
        when(bookingStaffNoteService.apply(eq("reject"), any(), eq("az")))
                .thenReturn(new BookingStaffNoteService.Applied(null, "ehtiyat yoxdur"));
        when(bookingItemRepository.findByBooking_IdOrderByIdAsc(1L)).thenReturn(List.of());

        BookingView out = service.reject(9L, false, 1L, new BookingRejectRequest(), "Asia/Baku", "az");

        assertEquals("rejected", out.getStatus());
        assertEquals("rejected", booking.getCancelReasonCode());
        assertEquals("ehtiyat yoxdur", booking.getCancelNote());
        assertNotNull(booking.getRejectedTime());
        assertNotNull(out.getRejectedTime());
        assertNull(booking.getAcceptedTime());
        verify(bookingPushService).rejected(booking);
        verify(bookingPushService, never()).accepted(any());
    }

    @Test
    void rejectKeepsRejectedWhenPushFails() {
        when(bookingStaffAccess.requireActive(9L, "az")).thenReturn(staff);
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));
        when(bookingStaffAccess.requireWritableBranch(staff, 7L, "az")).thenReturn(branch);
        when(bookingStaffNoteService.apply(eq("reject"), any(), eq("az")))
                .thenReturn(new BookingStaffNoteService.Applied(null, "ehtiyat yoxdur"));
        when(bookingItemRepository.findByBooking_IdOrderByIdAsc(1L)).thenReturn(List.of());
        doThrow(new RuntimeException("fcm")).when(bookingPushService).rejected(booking);

        BookingView out = service.reject(9L, false, 1L, new BookingRejectRequest(), "Asia/Baku", "az");

        assertEquals("rejected", out.getStatus());
        assertEquals("rejected", booking.getStatus());
        assertEquals("ehtiyat yoxdur", booking.getCancelNote());
    }

    @Test
    void startRejectsBeforeTheBookingDay() {
        booking.setStatus("confirmed");
        LocalDate day = LocalDate.now(StaffSlotWindows.ZONE).plusDays(1);
        booking.getRange().getCalendar().setDay(day);
        when(bookingStaffAccess.requireActive(9L, "az")).thenReturn(staff);
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));
        when(bookingStaffAccess.requireWritableBranch(staff, 7L, "az")).thenReturn(branch);

        ConflictException ex = assertThrows(ConflictException.class,
                () -> service.startProcessing(9L, false, 1L, "Asia/Baku", "az"));

        assertEquals("Rezerv " + day.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
                + " tarixinə yazılıb. Həmin gün hələ gəlməyib, ona görə xidmətə başlamaq olmaz.",
                ex.getMessage());
        assertEquals("confirmed", booking.getStatus());
        verify(bookingRepository, never()).saveAndFlush(any());
        verifyNoInteractions(bookingAuditService);
    }

    @Test
    void completeMarksAConfirmedBooking() {
        booking.setStatus("processing");
        when(bookingStaffAccess.requireActive(9L, "az")).thenReturn(staff);
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));
        when(bookingStaffAccess.requireWritableBranch(staff, 7L, "az")).thenReturn(branch);
        when(bookingItemRepository.findByBooking_IdOrderByIdAsc(1L)).thenReturn(List.of());
        when(bookingFeedbackService.open(booking)).thenReturn(BookingFeedback.builder().id(69L).build());

        BookingView out = service.complete(9L, false, 1L, null, "Asia/Baku", "az");

        assertEquals("completed", out.getStatus());
        assertNotNull(booking.getCompletedTime());
        assertNotNull(out.getCompletedTime());
        assertNull(booking.getRejectedTime());
        verify(bookingPushService).completed(booking, 69L);
        verify(bookingPushService, never()).accepted(any());
        verify(bookingPushService, never()).rejected(any());
    }

    @Test
    void completeSucceedsBeforeTheBookingDay() {
        booking.setStatus("processing");
        LocalDate day = LocalDate.now(StaffSlotWindows.ZONE).plusDays(1);
        booking.getRange().getCalendar().setDay(day);
        when(bookingStaffAccess.requireActive(9L, "az")).thenReturn(staff);
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));
        when(bookingStaffAccess.requireWritableBranch(staff, 7L, "az")).thenReturn(branch);
        when(bookingItemRepository.findByBooking_IdOrderByIdAsc(1L)).thenReturn(List.of());
        when(bookingFeedbackService.open(booking)).thenReturn(BookingFeedback.builder().id(69L).build());

        BookingView out = service.complete(9L, false, 1L, null, "Asia/Baku", "az");

        assertEquals("completed", out.getStatus());
        assertEquals("completed", booking.getStatus());
        assertNotNull(booking.getCompletedTime());
        verify(bookingPushService).completed(booking, 69L);
    }

    @Test
    void adminCompleteRejectsBeforeTheBookingDay() {
        booking.setStatus("processing");
        booking.getBranch().setCompletionMode("detailed");
        LocalDate day = LocalDate.now(StaffSlotWindows.ZONE).plusDays(2);
        booking.getRange().getCalendar().setDay(day);
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));

        ConflictException ex = assertThrows(ConflictException.class,
                () -> service.adminComplete(1L, new StaffCompleteRequest(), "Asia/Baku", "en"));

        assertEquals("This booking is scheduled for " + day.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
                + ". That day has not arrived yet, so the service cannot be completed.",
                ex.getMessage());
        assertEquals("processing", booking.getStatus());
        verify(bookingCompletionService, never()).write(any(), any(), any(), any());
    }

    @Test
    void refuseProcessingStoresTheReasonAndRejects() {
        booking.setStatus("processing");
        when(bookingStaffAccess.requireActive(9L, "az")).thenReturn(staff);
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));
        when(bookingStaffAccess.requireWritableBranch(staff, 7L, "az")).thenReturn(branch);
        when(bookingStaffNoteService.apply(eq("no_show"), any(), eq("az")))
                .thenReturn(new BookingStaffNoteService.Applied("no_show_1", "müştəri imtina etdi"));
        when(bookingItemRepository.findByBooking_IdOrderByIdAsc(1L)).thenReturn(List.of());

        BookingView out = service.refuse(9L, false, 1L, new BookingRejectRequest(), "Asia/Baku", "az");

        assertEquals("rejected", out.getStatus());
        assertEquals("rejected", booking.getStatus());
        assertEquals("no_show_1", booking.getCancelReasonCode());
        assertEquals("müştəri imtina etdi", booking.getCancelNote());
        assertNotNull(booking.getRejectedTime());
        assertNull(booking.getCompletedTime());
        verify(bookingPushService).rejected(booking);
        verify(bookingPushService, never()).noShow(any());
        verify(bookingPushService, never()).completed(any(), any());
    }

    @Test
    void refuseRejectsAConfirmedBooking() {
        booking.setStatus("confirmed");
        when(bookingStaffAccess.requireActive(9L, "az")).thenReturn(staff);
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));
        when(bookingStaffAccess.requireWritableBranch(staff, 7L, "az")).thenReturn(branch);

        ConflictException ex = assertThrows(ConflictException.class,
                () -> service.refuse(9L, false, 1L, new BookingRejectRequest(), "Asia/Baku", "az"));

        assertEquals("booking is not processing", ex.getMessage());
        assertEquals("confirmed", booking.getStatus());
        verify(bookingStaffNoteService, never()).apply(any(), any(), any());
    }

    @Test
    void rejectStillRequiresPending() {
        booking.setStatus("processing");
        when(bookingStaffAccess.requireActive(9L, "az")).thenReturn(staff);
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));
        when(bookingStaffAccess.requireWritableBranch(staff, 7L, "az")).thenReturn(branch);
        ConflictException ex = assertThrows(ConflictException.class,
                () -> service.reject(9L, false, 1L, new BookingRejectRequest(), "Asia/Baku", "az"));

        assertEquals("booking is not pending", ex.getMessage());
        assertEquals("processing", booking.getStatus());
        verify(bookingStaffNoteService, never()).apply(any(), any(), any());
        verify(bookingPushService, never()).rejected(any());
    }

    @Test
    void noShowStoresTheReason() {
        booking.setStatus("auto_accepted");
        when(bookingStaffAccess.requireActive(9L, "az")).thenReturn(staff);
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));
        when(bookingStaffAccess.requireWritableBranch(staff, 7L, "az")).thenReturn(branch);
        when(bookingStaffNoteService.apply(eq("no_show"), any(), eq("az")))
                .thenReturn(new BookingStaffNoteService.Applied("no_show_1", "gəlmədi"));
        when(bookingItemRepository.findByBooking_IdOrderByIdAsc(1L)).thenReturn(List.of());

        service.noShow(9L, false, 1L, new BookingRejectRequest(), "Asia/Baku", "az");

        assertEquals("no_show", booking.getStatus());
        assertEquals("no_show_1", booking.getCancelReasonCode());
        assertEquals("gəlmədi", booking.getCancelNote());
        assertNull(booking.getRejectedTime());
        assertNull(booking.getCompletedTime());
        verify(bookingPushService, never()).accepted(any());
        verify(bookingPushService, never()).rejected(any());
        verify(bookingPushService).noShow(booking);
    }

    @Test
    void hideKeepsStatusAndSkipsCustomerSide() {
        booking.setStatus("confirmed");
        when(bookingStaffAccess.requireActive(9L, "az")).thenReturn(staff);
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));
        when(bookingStaffAccess.requireWritableBranch(staff, 7L, "az")).thenReturn(branch);
        when(bookingItemRepository.findByBooking_IdOrderByIdAsc(1L)).thenReturn(List.of());

        BookingView out = service.hide(9L, false, 1L, "Asia/Baku", "az");

        assertEquals("confirmed", booking.getStatus());
        assertEquals("confirmed", out.getStatus());
        assertTrue(booking.getStaffHidden());
        verify(bookingRepository).save(booking);
        verify(staffBookingLiveService).refreshAfterCommit(7L);
        verify(staffBookingLiveService, never()).publishAfterCommit(any());
        verifyNoInteractions(bookingPushService);
        verifyNoInteractions(bookingCapacityService);
    }

    @Test
    void unhideClearsTheFlagAndKeepsStatus() {
        booking.setStatus("completed");
        booking.setStaffHidden(true);
        when(bookingStaffAccess.requireActive(9L, "az")).thenReturn(staff);
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));
        when(bookingStaffAccess.requireWritableBranch(staff, 7L, "az")).thenReturn(branch);
        when(bookingItemRepository.findByBooking_IdOrderByIdAsc(1L)).thenReturn(List.of());

        BookingView out = service.unhide(9L, false, 1L, "Asia/Baku", "az");

        assertEquals("completed", booking.getStatus());
        assertEquals("completed", out.getStatus());
        assertFalse(booking.getStaffHidden());
        verify(bookingRepository).save(booking);
        verify(staffBookingLiveService).refreshAfterCommit(7L);
        verifyNoInteractions(bookingPushService);
        verifyNoInteractions(bookingCapacityService);
    }

    @Test
    void inboxHiddenReturnsStaffHiddenRows() {
        booking.setStatus("confirmed");
        booking.setStaffHidden(true);
        when(bookingStaffAccess.requireActive(9L, "az")).thenReturn(staff);
        when(bookingStaffAccess.requireWritableBranch(staff, 7L, "az")).thenReturn(branch);
        when(bookingRepository.findHiddenByBranch_IdAndStatusIn(eq(7L), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(booking)));
        when(bookingItemRepository.findByBooking_IdIn(List.of(1L))).thenReturn(List.of());

        BookingInboxResponse out = service.inbox(9L, false, "hidden", 7L, 1, 200, "Asia/Baku", "az");

        assertEquals(1, out.getItems().size());
        assertEquals("confirmed", out.getItems().get(0).getStatus());
        verify(bookingRepository, never()).findByBranch_IdAndStatusInOrderByCreatedAtDesc(any(), any(), any());
    }

    @Test
    void headInboxHiddenSkipsTheVisibleBoard() {
        staff.setRole(BookingStaffRole.HEAD_ADMIN.name());
        booking.setStaffHidden(true);
        when(bookingStaffAccess.requireActive(9L, "az")).thenReturn(staff);
        when(bookingRepository.findHeadHiddenByDayDesc(any(), any(), any(), any(), any(), any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(booking)));
        when(bookingItemRepository.findByBooking_IdIn(List.of(1L))).thenReturn(List.of());

        BookingInboxResponse out = service.inbox(9L, false, "hidden", null, 1, 20, "Asia/Baku", "az");

        assertEquals(1, out.getItems().size());
        assertEquals(1L, out.getItems().get(0).getBookingId());
        verify(bookingRepository, never()).findHeadByDayAsc(any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void feedbackPageHeadWithoutBranchIsEveryBranch() {
        staff.setRole(BookingStaffRole.HEAD_ADMIN.name());
        when(bookingStaffAccess.requireActive(9L, "az")).thenReturn(staff);
        when(bookingFeedbackService.staffPage(eq(List.of()), eq(List.of()), eq(1))).thenReturn(emptyFeedbackPage());

        service.feedbackPage(9L, false, null, 1, "az");

        verify(bookingFeedbackService).staffPage(List.of(), List.of(), 1);
        verify(bookingStaffAccess, never()).requireWritableBranch(any(), any(), any());
    }

    @Test
    void feedbackPageHeadWithBranchUsesThatBranch() {
        staff.setRole(BookingStaffRole.HEAD_ADMIN.name());
        when(bookingStaffAccess.requireActive(9L, "az")).thenReturn(staff);
        when(bookingStaffAccess.requireWritableBranch(staff, 7L, "az")).thenReturn(branch);
        when(bookingFeedbackService.staffPage(eq(List.of(7L)), eq(List.of()), eq(2))).thenReturn(emptyFeedbackPage());

        service.feedbackPage(9L, false, 7L, 2, "az");

        verify(bookingFeedbackService).staffPage(List.of(7L), List.of(), 2);
    }

    @Test
    void feedbackPageBranchAdminUsesOwnBranch() {
        staff.setRole(BookingStaffRole.BRANCH_ADMIN.name());
        staff.setBranch(branch);
        when(bookingStaffAccess.requireActive(9L, "az")).thenReturn(staff);
        when(bookingFeedbackService.staffPage(eq(List.of(7L)), eq(List.of()), eq(1))).thenReturn(emptyFeedbackPage());

        service.feedbackPage(9L, false, null, 1, "az");

        verify(bookingFeedbackService).staffPage(List.of(7L), List.of(), 1);
        verify(bookingStaffAccess, never()).requireWritableBranch(any(), any(), any());
    }

    @Test
    void feedbackPageBranchAdminWithoutBranchIsForbidden() {
        staff.setRole(BookingStaffRole.BRANCH_ADMIN.name());
        staff.setBranch(null);
        when(bookingStaffAccess.requireActive(9L, "az")).thenReturn(staff);

        assertThrows(ForbiddenException.class, () -> service.feedbackPage(9L, false, null, 1, "az"));
        verifyNoInteractions(bookingFeedbackService);
    }

    @Test
    void feedbackPagePartnerAdminUsesTheSentBranch() {
        when(bookingStaffAccess.requireActive(9L, "az")).thenReturn(staff);
        when(bookingStaffAccess.requireWritableBranch(staff, 7L, "az")).thenReturn(branch);
        when(bookingFeedbackService.staffPage(eq(List.of(7L)), eq(List.of()), eq(1))).thenReturn(emptyFeedbackPage());

        service.feedbackPage(9L, false, 7L, 1, "az");

        verify(bookingFeedbackService).staffPage(List.of(7L), List.of(), 1);
    }

    private static StaffBookingFeedbackPage emptyFeedbackPage() {
        return StaffBookingFeedbackPage.builder()
                .items(List.of())
                .page(1)
                .pageSize(20)
                .total(0)
                .totalPages(1)
                .build();
    }

    private void stubInbox(List<Booking> rows) {
        when(bookingRepository.findByBranch_IdAndStatusInOrderByCreatedAtDesc(eq(7L), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(rows));
    }

    private Booking bookingOnDay(long id, String status, LocalDate day) {
        Calendar calendar = Calendar.builder().day(day).branch(branch).build();
        Range range = Range.builder()
                .rangeId(id)
                .start(day.atTime(9, 0).atZone(StaffSlotWindows.ZONE).toOffsetDateTime())
                .end(day.atTime(9, 30).atZone(StaffSlotWindows.ZONE).toOffsetDateTime())
                .calendar(calendar)
                .build();
        return Booking.builder()
                .id(id)
                .ref("CC-" + id)
                .status(status)
                .branch(branch)
                .range(range)
                .currency("AZN")
                .build();
    }

    private static Boolean stateOf(BookingInboxResponse out, long bookingId) {
        return out.getItems().stream()
                .filter(row -> bookingId == row.getBookingId())
                .findFirst()
                .orElseThrow()
                .getPartnerUiOpenClosedState();
    }
}
