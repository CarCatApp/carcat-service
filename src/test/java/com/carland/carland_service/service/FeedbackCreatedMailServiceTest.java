package com.carland.carland_service.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class FeedbackCreatedMailServiceTest {

    @Mock MailService mailService;

    @Test
    void sendsTheSameLetterToTheBookingList() {
        FeedbackCreatedMailService service = service(BookingCreatedMailService.DEFAULT_RECIPIENTS);
        FeedbackCreatedMailService.Notice notice = notice(
                12L, "support", "Support Topic", "tam mətn <b>burada</b>", 5, 44L, "0501112233",
                LocalDateTime.of(2026, 12, 28, 8, 5), null, null);

        service.send(notice);

        ArgumentCaptor<String> to = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(mailService, times(4)).sendPlainMail(to.capture(), eq("Yeni müraciət #12 — support"), html.capture());
        assertEquals(List.of(
                "azadisali@gmail.com",
                "niftalizadeaziz@gmail.com",
                "nemat.mirzayev@gmail.com",
                "Nemat.Mirzayev@carcat.app"
        ), to.getAllValues());
        String body = html.getValue();
        assertTrue(body.contains("<b>ID:</b> 12"));
        assertTrue(body.contains("<b>Type:</b> support"));
        assertTrue(body.contains("<b>Subject:</b> Support Topic"));
        assertTrue(body.contains("<b>Rating:</b> 5"));
        assertTrue(body.contains("<b>Customer ID:</b> 44"));
        assertTrue(body.contains("<b>Phone:</b> 0501112233"));
        assertTrue(body.contains("<b>Created:</b> 28 Dek 2026 12:05"));
        assertTrue(body.contains("tam mətn &lt;b&gt;burada&lt;/b&gt;"));
        assertFalse(body.contains("<b>burada</b>"));
        assertFalse(body.contains("null"));
        verify(mailService, never()).sendPlainMail(anyString(), anyString(), anyString(), anyString(), any());
    }

    @Test
    void allThreeTypesGoOut() {
        FeedbackCreatedMailService service = service("ops@x.com");
        service.send(notice(1L, "bug_report", "Bug", "qırıldı", null, 1L, "050", null, null, null));
        service.send(notice(2L, "feedback", "General Feedback", "yaxşı", 4, 1L, "050", null, null, null));
        service.send(notice(3L, "support", "Support Topic", "kömək", null, 1L, "050", null, null, null));

        verify(mailService).sendPlainMail(eq("ops@x.com"), eq("Yeni müraciət #1 — bug_report"), anyString());
        verify(mailService).sendPlainMail(eq("ops@x.com"), eq("Yeni müraciət #2 — feedback"), anyString());
        verify(mailService).sendPlainMail(eq("ops@x.com"), eq("Yeni müraciət #3 — support"), anyString());
    }

    @Test
    void emptyRatingAndPhotoAreDashesNotNull() {
        FeedbackCreatedMailService service = service("ops@x.com");
        service.send(notice(8L, "feedback", null, "  ", null, 9L, null, null, null, null));

        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(mailService).sendPlainMail(eq("ops@x.com"), eq("Yeni müraciət #8 — feedback"), html.capture());
        String body = html.getValue();
        assertTrue(body.contains("<b>Subject:</b> -"));
        assertTrue(body.contains("<b>Rating:</b> -"));
        assertTrue(body.contains("<b>Phone:</b> -"));
        assertTrue(body.contains("<b>Created:</b> -"));
        assertTrue(body.contains("<b>Photo:</b> -"));
        assertTrue(body.contains("<b>Description:</b><br/>-"));
        assertFalse(body.contains("null"));
    }

    @Test
    void photoIsAttachedAndNamedInTheLetter() {
        FeedbackCreatedMailService service = service("ops@x.com");
        byte[] photo = new byte[] {1, 2, 3, 4};
        service.send(notice(5L, "bug_report", "Ekran", "şəkil var", null, 2L, "050",
                LocalDateTime.of(2026, 12, 28, 8, 0), "shot.png", photo));

        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(mailService).sendPlainMail(
                eq("ops@x.com"),
                eq("Yeni müraciət #5 — bug_report"),
                html.capture(),
                eq("shot.png"),
                eq(photo));
        assertTrue(html.getValue().contains("<b>Photo:</b> əlavə olunub (shot.png)"));
        verify(mailService, never()).sendPlainMail(anyString(), anyString(), anyString());
    }

    @Test
    void fullDescriptionIsNotCut() {
        FeedbackCreatedMailService service = service("ops@x.com");
        String text = "birinci sətir\nikinci sətir və daha uzun mətn ".repeat(20).trim();
        service.send(notice(6L, "feedback", "Uzun", text, 3, 1L, "050", null, null, null));

        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(mailService).sendPlainMail(eq("ops@x.com"), anyString(), html.capture());
        assertTrue(html.getValue().contains("birinci sətir<br/>ikinci sətir"));
        assertTrue(html.getValue().contains(text.replace("\n", "<br/>")));
    }

    @Test
    void oneBadAddressDoesNotStopTheOthers() {
        FeedbackCreatedMailService service = service("a@x.com,b@x.com");
        doThrow(new RuntimeException("brevo"))
                .when(mailService).sendPlainMail(eq("a@x.com"), anyString(), anyString());

        service.send(notice(1L, "feedback", "S", "D", null, 1L, "050", null, null, null));

        verify(mailService).sendPlainMail(eq("b@x.com"), eq("Yeni müraciət #1 — feedback"), anyString());
    }

    @Test
    void blankListSendsNothing() {
        FeedbackCreatedMailService service = service("  ");
        service.send(notice(1L, "feedback", "S", "D", null, 1L, "050", null, null, null));
        verify(mailService, never()).sendPlainMail(anyString(), anyString(), anyString());
        verify(mailService, never()).sendPlainMail(anyString(), anyString(), anyString(), any(), any());
    }

    @Test
    void missingNoticeSendsNothing() {
        FeedbackCreatedMailService service = service("ops@x.com");
        service.send(null);
        service.send(notice(null, "feedback", "S", "D", null, 1L, "050", null, null, null));
        verify(mailService, never()).sendPlainMail(anyString(), anyString(), anyString());
    }

    private FeedbackCreatedMailService service(String emails) {
        return new FeedbackCreatedMailService(mailService, emails);
    }

    private static FeedbackCreatedMailService.Notice notice(
            Long id, String type, String subject, String description, Integer rating,
            Long customerId, String phone, LocalDateTime createdAt, String photoName, byte[] photo) {
        return new FeedbackCreatedMailService.Notice(
                id, type, subject, description, rating, customerId, phone, createdAt, photoName, photo);
    }
}
