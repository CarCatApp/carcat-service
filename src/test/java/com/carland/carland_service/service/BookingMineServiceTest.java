package com.carland.carland_service.service;

import com.carland.carland_service.dto.booking.BookingCancelRequest;
import com.carland.carland_service.dto.booking.BookingCancelReasonsResponse;
import com.carland.carland_service.dto.booking.BookingDetailResponse;
import com.carland.carland_service.dto.booking.BookingMineResponse;
import com.carland.carland_service.dto.booking.BookingPatchRequest;
import com.carland.carland_service.entity.Booking;
import com.carland.carland_service.entity.BookingCancelReason;
import com.carland.carland_service.entity.BookingItem;
import com.carland.carland_service.entity.BookingSelectedService;
import com.carland.carland_service.entity.Branch;
import com.carland.carland_service.entity.Calendar;
import com.carland.carland_service.entity.Car;
import com.carland.carland_service.entity.Customer;
import com.carland.carland_service.entity.Partner;
import com.carland.carland_service.entity.Range;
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
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingMineServiceTest {

    @Mock BookingRepository bookingRepository;
    @Mock BookingItemRepository bookingItemRepository;
    @Mock BookingSelectedServiceRepository bookingSelectedServiceRepository;
    @Mock BookingIndividualLineRepository individualLineRepository;
    @Mock BookingInspectionRepository inspectionRepository;
    @Mock CarRepository carRepository;
    @Mock BookingCreateService bookingCreateService;
    @Mock BookingCancelReasonRepository cancelReasonRepository;
    @Mock PartnerPhotoRepository partnerPhotoRepository;
    @Mock StaffBookingLiveService staffBookingLiveService;
    @Mock BookingPushService bookingPushService;
    @Mock BookingMessageRepository bookingMessageRepository;
    @Mock BookingFeedbackRepository bookingFeedbackRepository;
    @Mock BookingAuditService bookingAuditService;

    BookingMineService service;
    Booking booking;
    Branch branch;

    @BeforeEach
    void setUp() {
        service = new BookingMineService(
                bookingRepository, bookingItemRepository, bookingSelectedServiceRepository,
                individualLineRepository, inspectionRepository, carRepository,
                bookingCreateService, cancelReasonRepository, partnerPhotoRepository, new ObjectMapper(),
                staffBookingLiveService, bookingPushService, bookingMessageRepository, bookingFeedbackRepository,
                bookingAuditService);
        lenient().when(bookingFeedbackRepository.findByBookingId(any())).thenReturn(Optional.empty());
        lenient().when(bookingFeedbackRepository.findByBookingIdIn(any())).thenReturn(List.of());
        Partner hyper = Partner.builder().id(1L).name("Hyper").active(true).build();
        branch = Branch.builder().id(7L).name("Xeqani").address("Xeqani").active(true).partner(hyper).build();
        Calendar calendar = Calendar.builder().day(LocalDate.of(2026, 10, 27)).branch(branch).build();
        Range range = Range.builder()
                .rangeId(87L)
                .start(OffsetDateTime.parse("2026-10-27T05:00:00Z"))
                .end(OffsetDateTime.parse("2026-10-27T05:30:00Z"))
                .bookingMode("instant")
                .calendar(calendar)
                .build();
        booking = Booking.builder()
                .id(3L)
                .ref("CC-147055")
                .customerUserId(54L)
                .status("auto_accepted")
                .carId(55L)
                .vin("3FA6P0HDXKR168752")
                .branch(branch)
                .range(range)
                .priceMin(12900)
                .priceMax(12900)
                .currency("AZN")
                .build();
    }

    @Test
    void mineReturnsOwnerBookingsWithStartsAt() {
        @SuppressWarnings("unchecked")
        Page<Long> idPage = mock(Page.class);
        when(idPage.getContent()).thenReturn(List.of(3L));
        when(idPage.getTotalElements()).thenReturn(6L);
        when(bookingRepository.findLatestIdPerBranch(eq(54L), any(Pageable.class))).thenReturn(idPage);
        when(bookingRepository.findForMineByIdIn(any())).thenReturn(List.of(booking));
        when(bookingRepository.countGroupByStatus(54L))
                .thenReturn(List.<Object[]>of(new Object[]{"auto_accepted", 1L}));
        when(bookingItemRepository.findByBooking_IdIn(any())).thenReturn(List.of());

        BookingMineResponse out = service.mine(54L, null, null, 1, 20, null, "Asia/Baku");

        assertEquals(1, out.getItems().size());
        assertEquals("CC-147055", out.getItems().get(0).getRef());
        assertEquals("auto_accepted", out.getItems().get(0).getStatus());
        assertEquals(55L, out.getItems().get(0).getCarId());
        assertEquals("Xeqani", out.getItems().get(0).getBranchName());
        assertEquals("Xeqani", out.getItems().get(0).getBranchAddress());
        assertNull(out.getItems().get(0).getCanceledReason());
        assertEquals("Hyper", out.getItems().get(0).getPartnerName());
        assertEquals(1L, out.getItems().get(0).getPartnerId());
        assertEquals(7L, out.getItems().get(0).getBranchId());
        assertEquals("09:00", out.getItems().get(0).getStart());
        assertEquals("2026-10-27T09:00:00+04:00", out.getItems().get(0).getStartsAt());
        assertEquals(1L, out.getCounts().get("auto_accepted"));
        assertEquals(0L, out.getCounts().get("pending"));
        assertEquals(6L, out.getTotal());
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(bookingRepository).findLatestIdPerBranch(eq(54L), pageable.capture());
        assertTrue(pageable.getValue().getSort().isUnsorted());
        assertEquals(0, pageable.getValue().getPageNumber());
        assertEquals(20, pageable.getValue().getPageSize());
        assertEquals(0, out.getItems().get(0).getUnreadCount());
    }

    @Test
    void unreadCountIsBranchMessagesTheCustomerHasNotRead() {
        @SuppressWarnings("unchecked")
        Page<Long> idPage = mock(Page.class);
        when(idPage.getContent()).thenReturn(List.of(3L));
        when(idPage.getTotalElements()).thenReturn(1L);
        when(bookingRepository.findLatestIdPerBranch(eq(54L), any(Pageable.class))).thenReturn(idPage);
        when(bookingRepository.findForMineByIdIn(any())).thenReturn(List.of(booking));
        when(bookingRepository.countGroupByStatus(54L)).thenReturn(List.of());
        when(bookingItemRepository.findByBooking_IdIn(any())).thenReturn(List.of());
        when(bookingMessageRepository.countBranchUnreadByBookingId(any()))
                .thenReturn(List.<Object[]>of(new Object[]{3L, 2L}));

        BookingMineResponse list = service.mine(54L, null, null, 1, 20, null, "Asia/Baku");
        assertEquals(2, list.getItems().get(0).getUnreadCount());

        when(bookingRepository.findById(3L)).thenReturn(Optional.of(booking));
        when(bookingItemRepository.findByBooking_IdOrderByIdAsc(3L)).thenReturn(List.of());
        when(bookingMessageRepository.countBranchUnread(3L)).thenReturn(2L);

        BookingDetailResponse detail = service.detail(54L, "3", "Asia/Baku");
        assertEquals(2, detail.getUnreadCount());
    }

    @Test
    void mineReturnsTheWrittenCancelAndRejectNotes() {
        booking.setStatus("cancelled");
        booking.setCancelReasonCode("customer");
        booking.setCancelNote("yol bağlı");
        Booking rejected = Booking.builder()
                .id(4L)
                .ref("CC-147056")
                .customerUserId(54L)
                .status("rejected")
                .branch(branch)
                .range(booking.getRange())
                .cancelNote("zamanımız yoxdur")
                .build();
        when(bookingRepository.findLatestIdPerBranch(eq(54L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(3L, 4L)));
        when(bookingRepository.findForMineByIdIn(any())).thenReturn(List.of(rejected, booking));
        when(bookingRepository.countGroupByStatus(54L)).thenReturn(List.of());
        when(bookingItemRepository.findByBooking_IdIn(any())).thenReturn(List.of());

        BookingMineResponse out = service.mine(54L, null, null, 1, 20, null, "Asia/Baku");

        assertEquals("yol bağlı", out.getItems().get(0).getCanceledReason().getNote());
        assertEquals("Mən ləğv etdim", out.getItems().get(0).getCanceledReason().getCode());
        assertEquals("zamanımız yoxdur", out.getItems().get(1).getCanceledReason().getNote());
        assertEquals("Avto servis ləğv etdi", out.getItems().get(1).getCanceledReason().getCode());

        BookingMineResponse english = service.mine(54L, null, null, 1, 20, null, "Asia/Baku", "en");
        assertEquals("I cancelled", english.getItems().get(0).getCanceledReason().getCode());
        assertEquals("I cancelled", english.getItems().get(0).getCanceledReason().getTitle().get("en"));
        assertEquals(1, english.getItems().get(0).getCanceledReason().getTitle().size());
        assertEquals("The auto service cancelled", english.getItems().get(1).getCanceledReason().getCode());

        BookingMineResponse russian = service.mine(54L, null, null, 1, 20, null, "Asia/Baku", "ru");
        assertEquals("Я отменил", russian.getItems().get(0).getCanceledReason().getCode());
        assertEquals("Автосервис отменил", russian.getItems().get(1).getCanceledReason().getCode());
    }

    @Test
    void confirmedFilterAlsoLoadsAutoAccepted() {
        when(bookingRepository.findLatestIdPerBranchByStatusIn(eq(54L), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(3L)));
        when(bookingRepository.findForMineByIdIn(any())).thenReturn(List.of(booking));
        when(bookingRepository.countGroupByStatus(54L)).thenReturn(List.of());
        when(bookingItemRepository.findByBooking_IdIn(any())).thenReturn(List.of());

        service.mine(54L, "pending,confirmed", null, 1, 20, null, "Asia/Baku");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<String>> captor = ArgumentCaptor.forClass(Collection.class);
        verify(bookingRepository).findLatestIdPerBranchByStatusIn(eq(54L), captor.capture(), any(Pageable.class));
        assertTrue(captor.getValue().contains("pending"));
        assertTrue(captor.getValue().contains("confirmed"));
        assertTrue(captor.getValue().contains("auto_accepted"));
        assertTrue(captor.getValue().contains("processing"));
    }

    @Test
    void carIdFiltersList() {
        stubOwnedCar(55L, 54L);
        when(bookingRepository.findLatestIdPerBranchByCarId(eq(54L), eq(55L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(3L)));
        when(bookingRepository.findForMineByIdIn(any())).thenReturn(List.of(booking));
        when(bookingRepository.countGroupByStatusAndCarId(54L, 55L)).thenReturn(List.of());
        when(bookingItemRepository.findByBooking_IdIn(any())).thenReturn(List.of());

        BookingMineResponse out = service.mine(54L, null, 55L, 1, 20, null, "Asia/Baku");

        assertEquals(1, out.getItems().size());
        verify(bookingRepository).findLatestIdPerBranchByCarId(eq(54L), eq(55L), any(Pageable.class));
    }

    @Test
    void carAndStatusUseLatestPerBranchQuery() {
        stubOwnedCar(55L, 54L);
        when(bookingRepository.findLatestIdPerBranchByCarIdAndStatusIn(eq(54L), eq(55L), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(3L)));
        when(bookingRepository.findForMineByIdIn(any())).thenReturn(List.of(booking));
        when(bookingRepository.countGroupByStatusAndCarId(54L, 55L)).thenReturn(List.of());
        when(bookingItemRepository.findByBooking_IdIn(any())).thenReturn(List.of());

        service.mine(54L, "pending", 55L, 1, 20, null, "Asia/Baku");

        verify(bookingRepository).findLatestIdPerBranchByCarIdAndStatusIn(
                eq(54L), eq(55L), any(), any(Pageable.class));
    }

    @Test
    void recentlyPurposeKeepsLatestPerBranch() {
        when(bookingRepository.findLatestIdPerBranch(eq(54L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(3L)));
        when(bookingRepository.findForMineByIdIn(any())).thenReturn(List.of(booking));
        when(bookingRepository.countGroupByStatus(54L)).thenReturn(List.of());
        when(bookingItemRepository.findByBooking_IdIn(any())).thenReturn(List.of());

        service.mine(54L, null, null, 1, 20, null, "Asia/Baku", "az", " recently ");

        verify(bookingRepository).findLatestIdPerBranch(eq(54L), any(Pageable.class));
    }

    @Test
    void allPurposeReturnsEveryBookingNewestFirst() {
        Booking older = Booking.builder()
                .id(2L)
                .ref("CC-100")
                .customerUserId(54L)
                .status("pending")
                .branch(branch)
                .range(booking.getRange())
                .build();
        when(bookingRepository.findAllIds(eq(54L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(3L, 2L)));
        when(bookingRepository.findForMineByIdIn(any())).thenReturn(List.of(older, booking));
        when(bookingRepository.countGroupByStatus(54L)).thenReturn(List.of());
        when(bookingItemRepository.findByBooking_IdIn(any())).thenReturn(List.of());

        BookingMineResponse out = service.mine(54L, null, null, 1, 20, null, "Asia/Baku", "az", "all");

        assertEquals(List.of("CC-147055", "CC-100"), out.getItems().stream().map(item -> item.getRef()).toList());
        assertEquals(2L, out.getTotal());
        verify(bookingRepository).findAllIds(eq(54L), any(Pageable.class));
        verify(bookingRepository, never()).findLatestIdPerBranch(any(), any());
    }

    @Test
    void allPurposeKeepsStatusAndCarFilters() {
        stubOwnedCar(55L, 54L);
        when(bookingRepository.findAllIdsByCarIdAndStatusIn(eq(54L), eq(55L), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(3L)));
        when(bookingRepository.findForMineByIdIn(any())).thenReturn(List.of(booking));
        when(bookingRepository.countGroupByStatusAndCarId(54L, 55L)).thenReturn(List.of());
        when(bookingItemRepository.findByBooking_IdIn(any())).thenReturn(List.of());

        service.mine(54L, "pending", 55L, 1, 20, null, "Asia/Baku", "az", "ALL");

        verify(bookingRepository).findAllIdsByCarIdAndStatusIn(eq(54L), eq(55L), any(), any(Pageable.class));
    }

    @Test
    void unknownPurposeIsRejected() {
        MissingFieldException ex = assertThrows(MissingFieldException.class, () -> service.mine(
                54L, null, null, 1, 20, null, "Asia/Baku", "az", "latest"));
        assertEquals("purpose is invalid", ex.getMessage());
    }

    @Test
    void latestPerBranchKeepsNewestOfEachBranchNewestFirst() {
        Partner hyper = Partner.builder().id(1L).name("Hyper").build();
        Partner asmotors = Partner.builder().id(2L).name("Asmotors").build();
        Branch xaqani = Branch.builder().id(7L).name("Xaqani").partner(hyper).build();
        Branch babek = Branch.builder().id(8L).name("Babek").partner(hyper).build();
        Branch nizami = Branch.builder().id(9L).name("Nizami").partner(asmotors).build();
        Branch neftciler = Branch.builder().id(10L).name("Neftciler").partner(asmotors).build();

        Booking xaqaniOld = booked(11L, xaqani, "2026-10-01T10:00:00Z");
        Booking xaqaniTie = booked(19L, xaqani, "2026-10-10T10:00:00Z");
        Booking xaqaniNew = booked(20L, xaqani, "2026-10-10T10:00:00Z");
        Booking babekBook = booked(30L, babek, "2026-10-12T10:00:00Z");
        Booking nizamiBook = booked(31L, nizami, "2026-10-11T10:00:00Z");
        Booking neftcilerBook = booked(32L, neftciler, "2026-10-09T10:00:00Z");

        List<Booking> picked = BookingMineService.latestPerBranch(List.of(
                xaqaniOld, neftcilerBook, xaqaniTie, nizamiBook, xaqaniNew, babekBook));

        assertEquals(List.of(30L, 31L, 20L, 32L), picked.stream().map(Booking::getId).toList());
        assertEquals(8L, picked.get(0).getBranch().getId());
        assertEquals(7L, picked.get(2).getBranch().getId());
        assertEquals(1L, picked.get(0).getBranch().getPartner().getId());
        assertEquals(1L, picked.get(2).getBranch().getPartner().getId());
        assertEquals(2L, picked.get(1).getBranch().getPartner().getId());
        assertEquals(2L, picked.get(3).getBranch().getPartner().getId());
    }

    @Test
    void foreignCarIdIsForbidden() {
        stubOwnedCar(99L, 12L);
        assertThrows(ForbiddenException.class, () -> service.mine(54L, null, 99L, 1, 20, null, "Asia/Baku"));
    }

    @Test
    void unknownCarIdIsNotFound() {
        when(carRepository.findByCarId(404L)).thenReturn(null);
        assertThrows(ResourceNotFoundException.class, () -> service.mine(54L, null, 404L, 1, 20, null, "Asia/Baku"));
    }

    @Test
    void requiresUserId() {
        assertThrows(MissingFieldException.class,
                () -> service.mine(null, null, null, 1, 20, null, "Asia/Baku"));
    }

    @Test
    void parseCanceledAlias() {
        List<String> statuses = BookingMineService.parseStatuses("canceled");
        assertEquals(List.of("cancelled"), statuses);
    }

    @Test
    void detailByIdReturnsCarAndLines() {
        when(bookingRepository.findById(3L)).thenReturn(Optional.of(booking));
        when(bookingItemRepository.findByBooking_IdOrderByIdAsc(3L)).thenReturn(List.of(
                BookingItem.builder()
                        .serviceKey("pkg:hyper-extra")
                        .titleSnapshot("Hyper Extra")
                        .priceMin(12900)
                        .priceMax(12900)
                        .build()
        ));
        when(carRepository.findByCarId(55L)).thenReturn(Car.builder()
                .carId(55L)
                .vin("3FA6P0HDXKR168752")
                .brand("BMW")
                .model("3 Series")
                .modelYear(2019)
                .build());

        BookingDetailResponse out = service.detail(54L, "3", "Asia/Baku");

        assertEquals("CC-147055", out.getRef());
        assertEquals("auto_accepted", out.getStatus());
        assertEquals("BMW", out.getCar().getBrand());
        assertEquals(2019, out.getCar().getYear());
        assertEquals("Hyper Extra", out.getItems().get(0).getTitle());
        assertEquals("Xeqani", out.getBranchAddress());
        assertEquals(1L, out.getPartnerId());
        assertEquals("2026-10-27T09:00:00+04:00", out.getStartsAt());
        assertNull(out.getBookedPackage());
        assertTrue(out.getServices().isEmpty());
        assertNull(out.getCanceledBy());
    }

    @Test
    void detailReturnsPackageAndOfferedServiceNameWithoutPrice() {
        booking.setCarePackageId(8L);
        booking.setPackageName("Hyper Xaqani Extra");
        booking.setPackagePrice(28500);
        booking.setStatus("cancelled");
        when(bookingRepository.findById(3L)).thenReturn(Optional.of(booking));
        when(bookingItemRepository.findByBooking_IdOrderByIdAsc(3L)).thenReturn(List.of());
        when(bookingSelectedServiceRepository.findByBooking_IdOrderByIdAsc(3L)).thenReturn(List.of(
                BookingSelectedService.builder()
                        .offeredServiceId(12L)
                        .titleJson("{\"az\":\"Mühərrik yağı\",\"en\":\"Engine oil\",\"ru\":\"Моторное масло\"}")
                        .build()
        ));
        when(partnerPhotoRepository.existsByPartnerId(1L)).thenReturn(true);
        when(carRepository.findByCarId(55L)).thenReturn(null);

        BookingDetailResponse out = service.detail(54L, "3", "Asia/Baku", "ru");

        assertEquals(8L, out.getBookedPackage().getPackageId());
        assertEquals("Hyper Xaqani Extra", out.getBookedPackage().getName());
        assertEquals(28500, out.getBookedPackage().getPriceMin());
        assertEquals(28500, out.getBookedPackage().getPriceMax());
        assertEquals("qepik", out.getBookedPackage().getUnit());
        assertEquals("Моторное масло", out.getServices().get(0).getName());
        assertNull(out.getServices().get(0).getPriceMin());
        assertNull(out.getServices().get(0).getPriceMax());
        assertEquals("qepik", out.getServices().get(0).getUnit());
        assertEquals("cancelled", out.getCanceledBy());
        assertEquals("/api/v1/photo/for/partner/get/1", out.getLogoUrl());
    }

    @Test
    void detailByRef() {
        when(bookingRepository.findByRef("CC-147055")).thenReturn(Optional.of(booking));
        when(bookingItemRepository.findByBooking_IdOrderByIdAsc(3L)).thenReturn(List.of());
        when(carRepository.findByCarId(55L)).thenReturn(null);

        BookingDetailResponse out = service.detail(54L, "cc-147055", "Asia/Baku");

        assertEquals(3L, out.getBookingId());
        assertEquals(55L, out.getCar().getCarId());
    }

    @Test
    void detailForbiddenForOtherOwner() {
        when(bookingRepository.findById(3L)).thenReturn(Optional.of(booking));
        assertThrows(ForbiddenException.class, () -> service.detail(99L, "3", "Asia/Baku"));
    }

    @Test
    void detailMissingIsNotFound() {
        when(bookingRepository.findById(9L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.detail(54L, "9", "Asia/Baku"));
    }

    @Test
    void patchRejectedCannotEdit() {
        booking.setStatus("rejected");
        when(bookingRepository.findById(3L)).thenReturn(Optional.of(booking));
        assertThrows(ConflictException.class, () -> service.patch(
                54L, "3", BookingPatchRequest.builder().slotId(88L).build(), "Asia/Baku"));
        verify(bookingCreateService, never()).applyEdit(any(), any(), any());
    }

    @Test
    void patchCompletedCannotEdit() {
        booking.setStatus("completed");
        when(bookingRepository.findById(3L)).thenReturn(Optional.of(booking));
        ConflictException ex = assertThrows(ConflictException.class, () -> service.patch(
                54L, "3", BookingPatchRequest.builder().slotId(88L).build(), "Asia/Baku"));
        assertEquals("Completed bookings cannot be edited", ex.getMessage());
    }

    @Test
    void patchMovesSlot() {
        when(bookingRepository.findById(3L)).thenReturn(Optional.of(booking));
        when(bookingItemRepository.findByBooking_IdOrderByIdAsc(3L)).thenReturn(List.of());
        when(carRepository.findByCarId(55L)).thenReturn(null);

        BookingDetailResponse out = service.patch(
                54L, "3", BookingPatchRequest.builder().slotId(88L).build(), "Asia/Baku");

        assertEquals(3L, out.getBookingId());
        verify(bookingCreateService).applyEdit(booking, 88L, null);
    }

    @Test
    void cancelReasonsListsActive() {
        when(cancelReasonRepository.findByActiveTrueOrderBySortOrderAscIdAsc()).thenReturn(List.of(
                BookingCancelReason.builder()
                        .id(5L)
                        .code("change_of_plans")
                        .titleJson("{\"az\":\"Plan dəyişdi\",\"en\":\"Change of plans\",\"ru\":\"Планы изменились\"}")
                        .sortOrder(1)
                        .active(true)
                        .build()
        ));

        BookingCancelReasonsResponse out = service.cancelReasons("en");

        assertEquals(1, out.getItems().size());
        assertEquals(5L, out.getItems().get(0).getId());
        assertEquals("Change of plans", out.getItems().get(0).getTitle());
    }

    @Test
    void cancelPendingBooking() {
        stubCancelLookups();
        when(cancelReasonRepository.findById(5L)).thenReturn(Optional.of(reason("change_of_plans")));

        BookingDetailResponse out = service.cancel(
                54L, "3", BookingCancelRequest.builder().reasonId(5L).build(), "Asia/Baku");

        assertEquals("cancelled", out.getStatus());
        assertEquals("cancelled", booking.getStatus());
        assertEquals("change_of_plans", booking.getCancelReasonCode());
        assertEquals("Plan dəyişdi", booking.getCancelNote());
        assertEquals("Mən ləğv etdim", out.getCanceledReason().getCode());
        assertEquals("Mən ləğv etdim", out.getCanceledReason().getTitle().get("az"));
        assertEquals(1, out.getCanceledReason().getTitle().size());
        assertEquals("Plan dəyişdi", out.getCanceledReason().getNote());
        verify(staffBookingLiveService).refreshAfterCommit(7L, booking.getId());
        verify(bookingPushService).cancelled(booking, "auto_accepted");
    }

    @Test
    void cancelRejectsListAndTextTogether() {
        when(bookingRepository.findById(3L)).thenReturn(Optional.of(booking));

        assertThrows(ConflictException.class, () -> service.cancel(
                54L, "3", BookingCancelRequest.builder().reasonId(5L).reason("əl mətni").build(), "Asia/Baku"));
    }

    @Test
    void cancelManualTextDoesNotUseTheCatalogue() {
        stubCancelLookups();

        BookingDetailResponse out = service.cancel(
                54L, "3", BookingCancelRequest.builder().reason("yol bağlı").build(), "Asia/Baku");

        assertEquals("cancelled", booking.getStatus());
        assertNull(booking.getCancelReasonCode());
        assertEquals("yol bağlı", booking.getCancelNote());
        assertEquals("yol bağlı", out.getCanceledReason().getNote());
        verify(cancelReasonRepository, never()).findById(any());
    }

    @Test
    void cancelCompletedIsConflict() {
        booking.setStatus("completed");
        when(bookingRepository.findById(3L)).thenReturn(Optional.of(booking));

        ConflictException ex = assertThrows(ConflictException.class, () -> service.cancel(
                54L, "3", BookingCancelRequest.builder().reason("change_of_plans").build(), "Asia/Baku"));
        assertEquals(BookingMineService.PAST_OR_COMPLETED, ex.getMessage());
    }

    @Test
    void cancelPastStartIsConflict() {
        booking.getRange().setStart(OffsetDateTime.parse("2020-01-01T05:00:00Z"));
        booking.getRange().setEnd(OffsetDateTime.parse("2020-01-01T05:30:00Z"));
        when(bookingRepository.findById(3L)).thenReturn(Optional.of(booking));

        ConflictException ex = assertThrows(ConflictException.class, () -> service.cancel(
                54L, "3", BookingCancelRequest.builder().reason("change_of_plans").build(), "Asia/Baku"));
        assertEquals(BookingMineService.PAST_OR_COMPLETED, ex.getMessage());
    }

    @Test
    void cancelRejectedIsConflict() {
        booking.setStatus("rejected");
        when(bookingRepository.findById(3L)).thenReturn(Optional.of(booking));
        assertThrows(ConflictException.class, () -> service.cancel(
                54L, "3", BookingCancelRequest.builder().reason("change_of_plans").build(), "Asia/Baku"));
    }

    @Test
    void cancelUnknownReasonIsNotFound() {
        when(bookingRepository.findById(3L)).thenReturn(Optional.of(booking));
        when(cancelReasonRepository.findById(99L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.cancel(
                54L, "3", BookingCancelRequest.builder().reasonId(99L).build(), "Asia/Baku"));
    }

    private void stubCancelLookups() {
        when(bookingRepository.findById(3L)).thenReturn(Optional.of(booking));
        when(bookingItemRepository.findByBooking_IdOrderByIdAsc(3L)).thenReturn(List.of());
        when(carRepository.findByCarId(55L)).thenReturn(null);
    }

    private static BookingCancelReason reason(String code) {
        return BookingCancelReason.builder()
                .id(5L)
                .code(code)
                .titleJson("{\"az\":\"Plan dəyişdi\",\"en\":\"Change of plans\",\"ru\":\"Планы изменились\"}")
                .active(true)
                .build();
    }

    private static Booking booked(Long id, Branch branch, String createdAt) {
        return Booking.builder()
                .id(id)
                .ref("CC-" + id)
                .customerUserId(54L)
                .status("confirmed")
                .branch(branch)
                .createdAt(OffsetDateTime.parse(createdAt))
                .build();
    }

    private void stubOwnedCar(Long carId, Long ownerUserId) {
        Customer owner = Customer.builder().userId(ownerUserId).build();
        when(carRepository.findByCarId(carId)).thenReturn(Car.builder().carId(carId).customer(owner).build());
    }
}
