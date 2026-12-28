package com.carland.carland_service.service;

import com.carland.carland_service.entity.Booking;
import com.carland.carland_service.entity.BookingFeedback;
import com.carland.carland_service.entity.Branch;
import com.carland.carland_service.entity.Customer;
import com.carland.carland_service.entity.Partner;
import com.carland.carland_service.entity.Range;
import com.carland.carland_service.repository.BookingFeedbackRepository;
import com.carland.carland_service.repository.BookingRepository;
import com.carland.carland_service.repository.BranchRepository;
import com.carland.carland_service.repository.CustomerRepository;
import com.carland.carland_service.repository.PartnerRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingFeedbackMailServiceTest {

    @Mock MailService mailService;
    @Mock BookingFeedbackRepository feedbackRepository;
    @Mock BookingRepository bookingRepository;
    @Mock BranchRepository branchRepository;
    @Mock PartnerRepository partnerRepository;
    @Mock CustomerRepository customerRepository;

    @Test
    void submittedScoreGoesToTheBookingList() {
        BookingFeedbackMailService service = service(BookingCreatedMailService.DEFAULT_RECIPIENTS);
        stubSubmitted("yaxşı iş <b>");

        service.send(69L);

        ArgumentCaptor<String> to = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(mailService, times(4)).sendPlainMail(
                to.capture(), eq("Rezervasiya feedback CC-000031 — 5"), html.capture());
        assertEquals(List.of(
                "azadisali@gmail.com",
                "niftalizadeaziz@gmail.com",
                "nemat.mirzayev@gmail.com",
                "Nemat.Mirzayev@carcat.app"
        ), to.getAllValues());
        String body = html.getValue();
        assertTrue(body.contains("<b>ID:</b> 69"));
        assertTrue(body.contains("<b>Status:</b> submitted"));
        assertTrue(body.contains("<b>Rating:</b> 5"));
        assertTrue(body.contains("<b>Note:</b><br/>yaxşı iş &lt;b&gt;"));
        assertTrue(body.contains("<b>Booking:</b> CC-000031"));
        assertTrue(body.contains("<b>Appointment:</b> 28.12.2026 15:00"));
        assertTrue(body.contains("<b>Completed:</b> 28.12.2026 16:10"));
        assertTrue(body.contains("<b>Answered:</b> 28.12.2026 12:05"));
        assertTrue(body.contains("<b>Branch:</b> Babek"));
        assertTrue(body.contains("<b>Partner:</b> Hyper"));
        assertTrue(body.contains("<b>Name:</b> Ali"));
        assertTrue(body.contains("<b>Surname:</b> Vəli"));
        assertTrue(body.contains("<b>Phone:</b> 0501112233"));
        assertTrue(body.contains("<b>VIN:</b> VIN1"));
        assertFalse(body.contains("null"));
    }

    @Test
    void ratingWithoutNoteStillMails() {
        BookingFeedbackMailService service = service("ops@x.com");
        stubSubmitted(null);

        service.send(69L);

        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(mailService).sendPlainMail(eq("ops@x.com"), eq("Rezervasiya feedback CC-000031 — 5"), html.capture());
        String body = html.getValue();
        assertTrue(body.contains("<b>Status:</b> submitted"));
        assertTrue(body.contains("<b>Rating:</b> 5"));
        assertTrue(body.contains("<b>Note:</b><br/>-"));
        assertFalse(body.contains("null"));
    }

    @Test
    void rejectGoesOutWithDashesForScoreAndNote() {
        BookingFeedbackMailService service = service("ops@x.com");
        when(feedbackRepository.findById(69L)).thenReturn(Optional.of(BookingFeedback.builder()
                .id(69L)
                .bookingId(31L)
                .branchId(7L)
                .partnerId(1L)
                .customerUserId(54L)
                .visibilityStatus("rejected")
                .reactedAt(OffsetDateTime.of(2026, 12, 28, 8, 5, 0, 0, ZoneOffset.UTC))
                .build()));
        when(bookingRepository.findById(31L)).thenReturn(Optional.of(booking()));
        when(branchRepository.findById(7L)).thenReturn(Optional.of(Branch.builder().id(7L).name("Babek").build()));
        when(partnerRepository.findById(1L)).thenReturn(Optional.of(Partner.builder().id(1L).name("Hyper").build()));
        when(customerRepository.findByUserId(54L)).thenReturn(Customer.builder()
                .userId(54L).phoneNumber("0501112233").build());

        service.send(69L);

        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(mailService).sendPlainMail(eq("ops@x.com"), eq("Rezervasiya feedback CC-000031 — X"), html.capture());
        String body = html.getValue();
        assertTrue(body.contains("<b>Status:</b> rejected"));
        assertTrue(body.contains("<b>Rating:</b> -"));
        assertTrue(body.contains("<b>Note:</b><br/>-"));
        assertTrue(body.contains("<b>Name:</b> -"));
        assertTrue(body.contains("<b>Surname:</b> -"));
        assertFalse(body.contains("null"));
    }

    @Test
    void seenAndSentSendNothing() {
        BookingFeedbackMailService service = service("ops@x.com");
        when(feedbackRepository.findById(1L)).thenReturn(Optional.of(
                BookingFeedback.builder().id(1L).visibilityStatus("seen").build()));
        when(feedbackRepository.findById(2L)).thenReturn(Optional.of(
                BookingFeedback.builder().id(2L).visibilityStatus("sent").build()));

        service.send(1L);
        service.send(2L);
        service.send(null);

        verify(mailService, never()).sendPlainMail(anyString(), anyString(), anyString());
    }

    @Test
    void oneBadAddressDoesNotStopTheOthers() {
        BookingFeedbackMailService service = service("a@x.com,b@x.com");
        stubSubmitted("ok");
        doThrow(new RuntimeException("brevo"))
                .when(mailService).sendPlainMail(eq("a@x.com"), anyString(), anyString());

        service.send(69L);

        verify(mailService).sendPlainMail(eq("b@x.com"), eq("Rezervasiya feedback CC-000031 — 5"), anyString());
    }

    private void stubSubmitted(String note) {
        when(feedbackRepository.findById(69L)).thenReturn(Optional.of(BookingFeedback.builder()
                .id(69L)
                .bookingId(31L)
                .branchId(7L)
                .partnerId(1L)
                .customerUserId(54L)
                .visibilityStatus("submitted")
                .rating(5)
                .note(note)
                .reactedAt(OffsetDateTime.of(2026, 12, 28, 8, 5, 0, 0, ZoneOffset.UTC))
                .build()));
        when(bookingRepository.findById(31L)).thenReturn(Optional.of(booking()));
        when(branchRepository.findById(7L)).thenReturn(Optional.of(Branch.builder().id(7L).name("Babek").build()));
        when(partnerRepository.findById(1L)).thenReturn(Optional.of(Partner.builder().id(1L).name("Hyper").build()));
        when(customerRepository.findByUserId(54L)).thenReturn(Customer.builder()
                .userId(54L).name("Ali").surname("Vəli").phoneNumber("0501112233").build());
    }

    private static Booking booking() {
        return Booking.builder()
                .id(31L)
                .ref("CC-000031")
                .vin("VIN1")
                .range(Range.builder()
                        .start(OffsetDateTime.of(2026, 12, 28, 11, 0, 0, 0, ZoneOffset.UTC))
                        .build())
                .completedTime(OffsetDateTime.of(2026, 12, 28, 12, 10, 0, 0, ZoneOffset.UTC))
                .build();
    }

    private BookingFeedbackMailService service(String emails) {
        return new BookingFeedbackMailService(
                mailService, emails, feedbackRepository, bookingRepository,
                branchRepository, partnerRepository, customerRepository);
    }
}
