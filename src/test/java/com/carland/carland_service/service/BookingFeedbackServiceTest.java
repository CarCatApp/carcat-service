package com.carland.carland_service.service;

import com.carland.carland_service.dto.booking.BookingFeedbackResponse;
import com.carland.carland_service.dto.booking.BookingFeedbackSubmitRequest;
import com.carland.carland_service.dto.booking.StaffBookingFeedbackListRow;
import com.carland.carland_service.dto.booking.StaffBookingFeedbackPage;
import com.carland.carland_service.entity.Booking;
import com.carland.carland_service.entity.BookingFeedback;
import com.carland.carland_service.entity.Branch;
import com.carland.carland_service.entity.Customer;
import com.carland.carland_service.entity.Partner;
import com.carland.carland_service.entity.Range;
import com.carland.carland_service.exceptions.ConflictException;
import com.carland.carland_service.exceptions.ForbiddenException;
import com.carland.carland_service.exceptions.MissingFieldException;
import com.carland.carland_service.exceptions.ResourceNotFoundException;
import com.carland.carland_service.repository.BookingFeedbackRepository;
import com.carland.carland_service.repository.BookingRepository;
import com.carland.carland_service.repository.BranchRepository;
import com.carland.carland_service.repository.CustomerRepository;
import com.carland.carland_service.repository.PartnerRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingFeedbackServiceTest {

    @Mock BookingFeedbackRepository feedbackRepository;
    @Mock BookingRepository bookingRepository;
    @Mock BranchRepository branchRepository;
    @Mock PartnerRepository partnerRepository;
    @Mock CustomerRepository customerRepository;
    @Mock BookingFeedbackMailService bookingFeedbackMailService;
    @InjectMocks BookingFeedbackService service;

    Partner partner;
    Branch branch;
    Booking booking;
    BookingFeedback feedback;

    @BeforeEach
    void setUp() {
        partner = Partner.builder().id(1L).name("Hyper").active(true).build();
        branch = Branch.builder().id(7L).name("Babek").partner(partner).active(true).build();
        booking = Booking.builder().id(31L).ref("CC-000031").customerUserId(54L).branch(branch).build();
        feedback = BookingFeedback.builder()
                .id(69L)
                .bookingId(31L)
                .branchId(7L)
                .partnerId(1L)
                .customerUserId(54L)
                .visibilityStatus("sent")
                .build();
    }

    @Test
    void openCreatesSentRowAndLeavesReactedFalse() {
        when(feedbackRepository.findByBookingId(31L)).thenReturn(Optional.empty());
        when(feedbackRepository.saveAndFlush(any(BookingFeedback.class))).thenAnswer(inv -> {
            BookingFeedback row = inv.getArgument(0);
            row.setId(69L);
            return row;
        });

        BookingFeedback saved = service.open(booking);

        assertEquals(69L, saved.getId());
        assertEquals("sent", saved.getVisibilityStatus());
        assertEquals(7L, saved.getBranchId());
        assertEquals(1L, saved.getPartnerId());
        assertEquals(54L, saved.getCustomerUserId());
        assertEquals(false, booking.getFeedbackReacted());
    }

    @Test
    void openAgainDoesNotClearAReaction() {
        booking.setFeedbackReacted(true);
        feedback.setVisibilityStatus("submitted");
        when(feedbackRepository.findByBookingId(31L)).thenReturn(Optional.of(feedback));

        BookingFeedback again = service.open(booking);

        assertEquals(feedback, again);
        assertEquals(true, booking.getFeedbackReacted());
        verify(feedbackRepository, never()).saveAndFlush(any());
    }

    @Test
    void seenMovesSentToSeen() {
        booking.setFeedbackReacted(false);
        when(bookingRepository.findById(31L)).thenReturn(Optional.of(booking));
        when(feedbackRepository.findByBookingId(31L)).thenReturn(Optional.of(feedback));
        when(feedbackRepository.saveAndFlush(feedback)).thenReturn(feedback);

        BookingFeedbackResponse out = service.seen(54L, "31");

        assertEquals("seen", out.getVisibilityStatus());
        assertEquals(false, out.getFeedbackReacted());
        assertEquals(69L, out.getBookingFeedbackId());
        assertNull(out.getRating());
        verify(bookingFeedbackMailService, never()).send(any());
    }

    @Test
    void seenAgainStaysSeen() {
        feedback.setVisibilityStatus("seen");
        when(bookingRepository.findByRef("CC-000031")).thenReturn(Optional.of(booking));
        when(feedbackRepository.findByBookingId(31L)).thenReturn(Optional.of(feedback));

        BookingFeedbackResponse out = service.seen(54L, "CC-000031");

        assertEquals("seen", out.getVisibilityStatus());
        verify(feedbackRepository, never()).saveAndFlush(any());
    }

    @Test
    void seenAfterSubmitIsClosed() {
        feedback.setVisibilityStatus("submitted");
        when(bookingRepository.findById(31L)).thenReturn(Optional.of(booking));
        when(feedbackRepository.findByBookingId(31L)).thenReturn(Optional.of(feedback));

        assertThrows(ConflictException.class, () -> service.seen(54L, "31"));
    }

    @Test
    void rejectSetsReacted() {
        when(bookingRepository.findById(31L)).thenReturn(Optional.of(booking));
        when(feedbackRepository.findByBookingId(31L)).thenReturn(Optional.of(feedback));
        when(feedbackRepository.saveAndFlush(feedback)).thenReturn(feedback);

        BookingFeedbackResponse out = service.reject(54L, "31");

        assertEquals("rejected", out.getVisibilityStatus());
        assertEquals(true, out.getFeedbackReacted());
        assertEquals(true, booking.getFeedbackReacted());
        assertNull(feedback.getRating());
        verify(bookingFeedbackMailService).send(69L);
    }

    @Test
    void rejectAgainDoesNotMailTwice() {
        feedback.setVisibilityStatus("rejected");
        booking.setFeedbackReacted(true);
        when(bookingRepository.findById(31L)).thenReturn(Optional.of(booking));
        when(feedbackRepository.findByBookingId(31L)).thenReturn(Optional.of(feedback));

        BookingFeedbackResponse out = service.reject(54L, "31");

        assertEquals("rejected", out.getVisibilityStatus());
        verify(bookingFeedbackMailService, never()).send(any());
        verify(feedbackRepository, never()).saveAndFlush(any());
    }

    @Test
    void rejectAfterSubmitConflicts() {
        feedback.setVisibilityStatus("submitted");
        when(bookingRepository.findById(31L)).thenReturn(Optional.of(booking));
        when(feedbackRepository.findByBookingId(31L)).thenReturn(Optional.of(feedback));

        assertThrows(ConflictException.class, () -> service.reject(54L, "31"));
    }

    @Test
    void submitBlankNoteStoresNullAndRefreshesAverage() {
        feedback.setVisibilityStatus("seen");
        when(bookingRepository.findById(31L)).thenReturn(Optional.of(booking));
        when(feedbackRepository.findByBookingId(31L)).thenReturn(Optional.of(feedback));
        when(feedbackRepository.saveAndFlush(feedback)).thenReturn(feedback);
        when(branchRepository.findById(7L)).thenReturn(Optional.of(branch));
        when(feedbackRepository.findByBranchIdAndVisibilityStatus(7L, "submitted")).thenReturn(List.of(
                BookingFeedback.builder().rating(4).build(),
                BookingFeedback.builder().rating(5).build()));
        when(feedbackRepository.findByPartnerIdAndVisibilityStatus(1L, "submitted")).thenReturn(List.of(
                BookingFeedback.builder().rating(4).build(),
                BookingFeedback.builder().rating(5).build(),
                BookingFeedback.builder().rating(5).build()));
        when(branchRepository.save(branch)).thenReturn(branch);
        when(partnerRepository.save(partner)).thenReturn(partner);

        BookingFeedbackResponse out = service.submit(54L, "31", BookingFeedbackSubmitRequest.builder()
                .rating(5)
                .note("   ")
                .build());

        assertEquals("submitted", out.getVisibilityStatus());
        assertEquals(5, out.getRating());
        assertNull(out.getNote());
        assertTrue(out.getFeedbackReacted());
        assertEquals(4.5, branch.getRating());
        assertEquals(2L, branch.getRatingCount());
        assertEquals(4.7, partner.getRating());
        assertEquals(3L, partner.getRatingCount());
        verify(bookingFeedbackMailService).send(69L);
    }

    @Test
    void submitKeepsATwoCharacterNote() {
        when(bookingRepository.findById(31L)).thenReturn(Optional.of(booking));
        when(feedbackRepository.findByBookingId(31L)).thenReturn(Optional.of(feedback));
        when(feedbackRepository.saveAndFlush(feedback)).thenReturn(feedback);
        when(branchRepository.findById(7L)).thenReturn(Optional.of(branch));
        when(feedbackRepository.findByBranchIdAndVisibilityStatus(7L, "submitted"))
                .thenReturn(List.of(BookingFeedback.builder().rating(5).build()));
        when(feedbackRepository.findByPartnerIdAndVisibilityStatus(1L, "submitted"))
                .thenReturn(List.of(BookingFeedback.builder().rating(5).build()));
        when(branchRepository.save(branch)).thenReturn(branch);
        when(partnerRepository.save(partner)).thenReturn(partner);

        BookingFeedbackResponse out = service.submit(54L, "31", BookingFeedbackSubmitRequest.builder()
                .rating(5)
                .note("  ok  ")
                .build());

        assertEquals("ok", out.getNote());
        verify(bookingFeedbackMailService).send(69L);
    }

    @Test
    void mailFailureDoesNotUndoSubmit() {
        feedback.setVisibilityStatus("seen");
        when(bookingRepository.findById(31L)).thenReturn(Optional.of(booking));
        when(feedbackRepository.findByBookingId(31L)).thenReturn(Optional.of(feedback));
        when(feedbackRepository.saveAndFlush(feedback)).thenReturn(feedback);
        when(branchRepository.findById(7L)).thenReturn(Optional.of(branch));
        when(feedbackRepository.findByBranchIdAndVisibilityStatus(7L, "submitted"))
                .thenReturn(List.of(BookingFeedback.builder().rating(4).build()));
        when(feedbackRepository.findByPartnerIdAndVisibilityStatus(1L, "submitted"))
                .thenReturn(List.of(BookingFeedback.builder().rating(4).build()));
        when(branchRepository.save(branch)).thenReturn(branch);
        when(partnerRepository.save(partner)).thenReturn(partner);
        doThrow(new RuntimeException("brevo")).when(bookingFeedbackMailService).send(69L);

        BookingFeedbackResponse out = service.submit(54L, "31", BookingFeedbackSubmitRequest.builder()
                .rating(4)
                .note("yaxşı")
                .build());

        assertEquals("submitted", out.getVisibilityStatus());
        assertEquals(4, out.getRating());
    }

    @Test
    void submitRejectsOneCharacterAndZeroAndNull() {
        assertThrows(MissingFieldException.class, () -> BookingFeedbackService.normalizeNote(" a "));
        assertThrows(MissingFieldException.class, () -> BookingFeedbackService.requireRating(0));
        assertThrows(MissingFieldException.class, () -> BookingFeedbackService.requireRating(null));
        assertNull(BookingFeedbackService.normalizeNote("  "));
        assertEquals(5, BookingFeedbackService.requireRating(5));
    }

    @Test
    void submitAfterRejectConflicts() {
        feedback.setVisibilityStatus("rejected");
        when(bookingRepository.findById(31L)).thenReturn(Optional.of(booking));
        when(feedbackRepository.findByBookingId(31L)).thenReturn(Optional.of(feedback));

        assertThrows(ConflictException.class, () -> service.submit(54L, "31",
                BookingFeedbackSubmitRequest.builder().rating(4).note("yaxşı").build()));
    }

    @Test
    void otherCustomerIsForbidden() {
        when(bookingRepository.findById(31L)).thenReturn(Optional.of(booking));

        assertThrows(ForbiddenException.class, () -> service.seen(99L, "31"));
    }

    @Test
    void missingFeedbackIsNotFound() {
        when(bookingRepository.findById(31L)).thenReturn(Optional.of(booking));
        when(feedbackRepository.findByBookingId(31L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.seen(54L, "31"));
    }

    @Test
    void staffPageKeepsWaitingRejectedAndSubmitted() {
        Booking waitingBooking = Booking.builder().id(31L).ref("CC-000031").branch(branch).build();
        Booking closedBooking = Booking.builder().id(32L).ref("CC-000032").branch(branch).build();
        Range range = Range.builder().start(OffsetDateTime.parse("2026-10-26T05:00:00Z")).build();
        Booking scoredBooking = Booking.builder().id(33L).ref("CC-000033").branch(branch).range(range).build();
        BookingFeedback waiting = BookingFeedback.builder()
                .id(1L).bookingId(31L).branchId(7L).customerUserId(54L)
                .visibilityStatus("sent")
                .createdAt(OffsetDateTime.parse("2026-10-26T06:00:00Z"))
                .build();
        BookingFeedback closed = BookingFeedback.builder()
                .id(2L).bookingId(32L).branchId(7L).customerUserId(55L)
                .visibilityStatus("rejected")
                .createdAt(OffsetDateTime.parse("2026-10-26T07:00:00Z"))
                .reactedAt(OffsetDateTime.parse("2026-10-26T08:00:00Z"))
                .build();
        BookingFeedback scored = BookingFeedback.builder()
                .id(3L).bookingId(33L).branchId(7L).customerUserId(56L)
                .visibilityStatus("submitted").rating(4).note("yaxşı")
                .createdAt(OffsetDateTime.parse("2026-10-26T09:00:00Z"))
                .reactedAt(OffsetDateTime.parse("2026-10-26T10:15:00Z"))
                .build();
        when(feedbackRepository.findAll(org.mockito.ArgumentMatchers.<Specification<BookingFeedback>>any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(scored, closed, waiting)));
        when(bookingRepository.findAllById(any())).thenReturn(List.of(waitingBooking, closedBooking, scoredBooking));
        when(customerRepository.findAllById(any())).thenReturn(List.of(
                Customer.builder().userId(54L).name("Leyla").surname("Qasımova").build(),
                Customer.builder().userId(56L).name("Aysu").build()));
        when(branchRepository.findAllById(any())).thenReturn(List.of(branch));

        StaffBookingFeedbackPage out = service.staffPage(List.of(7L), List.of(), 0);

        assertEquals(1, out.getPage());
        assertEquals(20, out.getPageSize());
        assertEquals(3, out.getItems().size());
        StaffBookingFeedbackListRow first = out.getItems().get(0);
        assertEquals("submitted", first.getVisibilityStatus());
        assertEquals(4, first.getRating());
        assertEquals("yaxşı", first.getNote());
        assertEquals("CC-000033", first.getRef());
        assertEquals("Aysu", first.getCustomerName());
        assertEquals("Babek", first.getBranchName());
        assertEquals("26.10.2026 09:00", first.getAppointment());
        assertEquals("26.10.2026 14:15", first.getReactedAt());
        StaffBookingFeedbackListRow second = out.getItems().get(1);
        assertEquals("rejected", second.getVisibilityStatus());
        assertNull(second.getRating());
        assertEquals("26.10.2026 12:00", second.getReactedAt());
        StaffBookingFeedbackListRow third = out.getItems().get(2);
        assertEquals("sent", third.getVisibilityStatus());
        assertEquals("Leyla Qasımova", third.getCustomerName());
        assertNull(third.getRating());
        assertNull(third.getNote());

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(feedbackRepository).findAll(org.mockito.ArgumentMatchers.<Specification<BookingFeedback>>any(), pageable.capture());
        assertEquals(0, pageable.getValue().getPageNumber());
        assertEquals(20, pageable.getValue().getPageSize());
        assertEquals(Sort.Direction.DESC, pageable.getValue().getSort().getOrderFor("id").getDirection());
    }

    @Test
    void averageRoundsToOneDecimal() {
        assertEquals(4.7, BookingFeedbackService.average(List.of(4, 5, 5)));
        assertNull(BookingFeedbackService.average(List.of()));
        assertFalse(BookingFeedbackService.average(List.of(1, 2)).isNaN());
    }
}
