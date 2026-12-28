package com.carland.carland_service.service.impl;

import com.carland.carland_service.service.MailService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;


/**
 * tr: MailService'in Brevo (eski adıyla Sendinblue) SMTP API üzerinden çalışan implementasyonudur.
 * en: Implementation of MailService backed by the Brevo (formerly Sendinblue) SMTP API.
 */
@Service
@RequiredArgsConstructor
public class BrevoMailServiceImpl implements MailService {

    private final RestTemplate restTemplate;

    @Value("${brevo.api-key}")
    private String brevoApiKey;

    private static final String BREVO_URL = "https://api.brevo.com/v3/smtp/email";

    @Override
    public void sendPlainMail(String toEmail, String subject, String htmlContent) {
        sendPlainMail(toEmail, subject, htmlContent, null, null);
    }

    @Override
    public void sendPlainMail(String toEmail, String subject, String htmlContent, String attachmentName, byte[] attachment) {
        try {
            Map<String, Object> body = new HashMap<>();
            body.put("sender", Map.of("name", "CarCat", "email", "noreply@digital-innovation.agency"));
            body.put("to", List.of(Map.of("email", toEmail)));
            body.put("subject", subject);
            body.put("htmlContent", htmlContent);
            if (attachment != null && attachment.length > 0) {
                String name = (attachmentName == null || attachmentName.isBlank()) ? "attachment" : attachmentName.trim();
                body.put("attachment", List.of(Map.of(
                        "name", name,
                        "content", Base64.getEncoder().encodeToString(attachment))));
            }

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.setAccept(List.of(MediaType.APPLICATION_JSON));
            headers.add("api-key", brevoApiKey);

            ResponseEntity<String> response = restTemplate.postForEntity(
                    BREVO_URL, new HttpEntity<>(body, headers), String.class);
            if (!response.getStatusCode().is2xxSuccessful()) {
                throw new RuntimeException("Brevo error: " + response.getBody());
            }
        } catch (HttpClientErrorException e) {
            throw new RuntimeException("Brevo 4xx error: " + e.getResponseBodyAsString(), e);
        } catch (HttpServerErrorException e) {
            throw new RuntimeException("Brevo 5xx error: " + e.getResponseBodyAsString(), e);
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("Mail göndərilərkən xəta baş verdi", e);
        }
    }
}
