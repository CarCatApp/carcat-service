package com.carland.carland_service.service.impl;

import com.carland.carland_service.dto.request.FeedbackRequest;
import com.carland.carland_service.dto.response.FeedbackResponse;
import com.carland.carland_service.entity.Feedback;
import com.carland.carland_service.exceptions.MissingFieldException;
import com.carland.carland_service.repository.FeedbackPhotoRepository;
import com.carland.carland_service.repository.FeedbackRepository;
import com.carland.carland_service.service.FeedbackCreatedMailService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FeedbackServiceImplTest {

    @Mock FeedbackRepository feedbackRepository;
    @Mock FeedbackPhotoRepository feedbackPhotoRepository;
    @Mock FeedbackCreatedMailService feedbackCreatedMailService;
    @InjectMocks FeedbackServiceImpl service;

    @Test
    void savedRequestMailsOnceAndReturnsTicket() {
        when(feedbackRepository.save(any(Feedback.class))).thenAnswer(inv -> {
            Feedback row = inv.getArgument(0);
            row.setFeedbackId(21L);
            row.setCreatedAt(LocalDateTime.of(2026, 12, 28, 8, 0));
            return row;
        });

        FeedbackResponse response = service.pushFeedback(
                null,
                FeedbackRequest.builder().type("support").subject("Support Topic").description("kömək").build(),
                "0501112233",
                "44",
                "az");

        assertEquals(21L, response.getTicketId());
        ArgumentCaptor<FeedbackCreatedMailService.Notice> notice =
                ArgumentCaptor.forClass(FeedbackCreatedMailService.Notice.class);
        verify(feedbackCreatedMailService).send(notice.capture());
        assertEquals(21L, notice.getValue().feedbackId());
        assertEquals("support", notice.getValue().type());
        assertEquals("kömək", notice.getValue().description());
        assertEquals(44L, notice.getValue().customerId());
        assertEquals("0501112233", notice.getValue().phone());
    }

    @Test
    void photoBytesTravelWithTheNotice() {
        when(feedbackRepository.save(any(Feedback.class))).thenAnswer(inv -> {
            Feedback row = inv.getArgument(0);
            row.setFeedbackId(22L);
            return row;
        });
        byte[] png = new byte[] {
                (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
                0, 0, 0, 0, 0, 0, 0, 0
        };
        MockMultipartFile file = new MockMultipartFile("file", "shot.png", "image/png", png);

        service.pushFeedback(
                file,
                FeedbackRequest.builder().type("bug_report").subject("Ekran").description("qırıq").rating(2).build(),
                "050",
                "7",
                "az");

        ArgumentCaptor<FeedbackCreatedMailService.Notice> notice =
                ArgumentCaptor.forClass(FeedbackCreatedMailService.Notice.class);
        verify(feedbackCreatedMailService).send(notice.capture());
        assertEquals("shot.png", notice.getValue().photoFileName());
        assertArrayEquals(png, notice.getValue().photoBytes());
        verify(feedbackPhotoRepository).save(any());
    }

    @Test
    void mailFailureDoesNotFailTheCustomer() {
        when(feedbackRepository.save(any(Feedback.class))).thenAnswer(inv -> {
            Feedback row = inv.getArgument(0);
            row.setFeedbackId(23L);
            return row;
        });
        doThrow(new RuntimeException("brevo")).when(feedbackCreatedMailService).send(any());

        FeedbackResponse response = service.pushFeedback(
                null,
                FeedbackRequest.builder().type("feedback").subject("General Feedback").description("ok").build(),
                "050",
                "3",
                "az");

        assertEquals(23L, response.getTicketId());
        verify(feedbackRepository).save(any(Feedback.class));
    }

    @Test
    void unknownTypeDoesNotSaveOrMail() {
        assertThrows(MissingFieldException.class, () -> service.pushFeedback(
                null,
                FeedbackRequest.builder().type("other").subject("X").description("Y").build(),
                "050",
                "3",
                "az"));
        verify(feedbackRepository, never()).save(any());
        verify(feedbackCreatedMailService, never()).send(any());
    }
}
