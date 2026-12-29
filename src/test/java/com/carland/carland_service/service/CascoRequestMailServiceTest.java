package com.carland.carland_service.service;

import com.carland.carland_service.dto.response.VisitHistoryItemResponse;
import com.carland.carland_service.dto.response.VisitServiceLineResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class CascoRequestMailServiceTest {

    @Mock MailService mailService;

    @Test
    void sendsTheSameLetterToTheFixedList() {
        CascoRequestMailService service = new CascoRequestMailService(mailService);
        LocalDateTime at = LocalDateTime.of(2026, 12, 29, 8, 5);
        CascoRequestMailService.Notice notice = notice(at, List.of(visit()));

        assertTrue(service.send(notice));

        ArgumentCaptor<String> to = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(mailService, times(5)).sendPlainMail(to.capture(), eq("Kasko sorğusu #12 — 10 XX 000"), html.capture());
        assertEquals(CascoRequestMailService.RECIPIENTS, to.getAllValues());
        String body = html.getValue();
        assertTrue(body.contains("<b>Ad:</b> Əli"));
        assertTrue(body.contains("<b>VIN:</b> WBAJA9C50KB123456"));
        assertTrue(body.contains("<b>Marka:</b> BMW"));
        assertTrue(body.contains("Yağ dəyişimi"));
        assertTrue(body.contains("ok &lt;b&gt;"));
        assertFalse(body.contains("<b>ok"));
        String clock = at.atZone(ZoneId.systemDefault())
                .withZoneSameInstant(ZoneId.of("Asia/Baku"))
                .format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"));
        assertTrue(body.contains(clock));
        assertFalse(clock.toLowerCase().contains("am"));
        assertFalse(clock.toLowerCase().contains("pm"));
        assertTrue(CascoRequestMailService.RECIPIENTS.contains("niftalizadeaziz@gmail.com"));
        assertTrue(CascoRequestMailService.RECIPIENTS.contains("beshirov.ismayil@gmail.com"));
    }

    @Test
    void emptyHistoryAndOneFailedAddress() {
        CascoRequestMailService service = new CascoRequestMailService(mailService);
        doThrow(new RuntimeException("brevo")).when(mailService)
                .sendPlainMail(eq("Nemat.Mirzayev@carcat.app"), anyString(), anyString());

        assertTrue(service.send(notice(LocalDateTime.of(2026, 12, 29, 8, 5), List.of())));
        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(mailService, times(5)).sendPlainMail(anyString(), anyString(), html.capture());
        assertTrue(html.getAllValues().get(0).contains("Servis tarixçəsi yoxdur"));
    }

    @Test
    void allAddressesFail() {
        CascoRequestMailService service = new CascoRequestMailService(mailService);
        doThrow(new RuntimeException("brevo")).when(mailService)
                .sendPlainMail(anyString(), anyString(), anyString());

        assertFalse(service.send(notice(LocalDateTime.now(), List.of())));
        service.send(null);
        verify(mailService, times(5)).sendPlainMail(anyString(), anyString(), anyString());
    }

    @Test
    void missingNoticeSendsNothing() {
        CascoRequestMailService service = new CascoRequestMailService(mailService);
        assertFalse(service.send(null));
        verify(mailService, never()).sendPlainMail(anyString(), anyString(), anyString());
    }

    private static CascoRequestMailService.Notice notice(LocalDateTime at, List<VisitHistoryItemResponse> visits) {
        return new CascoRequestMailService.Notice(
                12L, at, 7L, "Əli", "Məmmədov", "0501112233", "ali@mail.az", "ABC1234", "MALE",
                "10 XX 000", "WBAJA9C50KB123456", "BMW", "320", "2018", "Qara", "Benzin",
                "1998 sm³", "Avtomat", "Sedan", "45000 km", null, null, null, visits);
    }

    private static VisitHistoryItemResponse visit() {
        return VisitHistoryItemResponse.builder()
                .date(LocalDate.of(2026, 3, 12))
                .branchName("Babək")
                .mileage(45000)
                .services(List.of(VisitServiceLineResponse.builder().serviceName("Yağ dəyişimi ok <b>").build()))
                .build();
    }
}
