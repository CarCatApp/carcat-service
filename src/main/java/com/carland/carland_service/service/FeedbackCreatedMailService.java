package com.carland.carland_service.service;

import com.carland.carland_service.util.AdminDateFormats;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * tr: Hər yeni feedback commit olandan sonra eyni məktub yeni rezervasiya siyahısına gedir.
 *     Brevo xətası müraciəti geri almır. Boş sahə "-" olur, "null" yazılmır.
 * en: After every new feedback commits, the same letter goes to the new-booking address list.
 *     A Brevo failure does not undo the request. An empty field is "-", never "null".
 */
@Service
@Slf4j
public class FeedbackCreatedMailService {

    static final String DASH = BookingCreatedMailService.DASH;

    private final MailService mailService;
    private final List<String> recipients;

    public FeedbackCreatedMailService(
            MailService mailService,
            @Value("${booking.notify.emails:" + BookingCreatedMailService.DEFAULT_RECIPIENTS + "}") String emails) {
        this.mailService = mailService;
        this.recipients = BookingCreatedMailService.parse(emails);
    }

    /**
     * tr: Commitdən sonra çağrılır. Müştəri cavabını Brevo gözləmir.
     * en: Called after commit. The customer response does not wait for Brevo.
     */
    @Async
    public void send(Notice notice) {
        if (notice == null || notice.feedbackId() == null) {
            return;
        }
        if (recipients.isEmpty()) {
            return;
        }
        String subject = subject(notice);
        String html = body(notice);
        boolean photo = notice.photoBytes() != null && notice.photoBytes().length > 0;
        String fileName = photoName(notice);
        for (String to : recipients) {
            try {
                if (photo) {
                    mailService.sendPlainMail(to, subject, html, fileName, notice.photoBytes());
                } else {
                    mailService.sendPlainMail(to, subject, html);
                }
            } catch (Exception ex) {
                log.warn("FEEDBACK_CREATED_MAIL_FAIL | id={} type={} to={} error={}",
                        notice.feedbackId(), notice.type(), to, ex.getClass().getSimpleName());
            }
        }
    }

    static String subject(Notice notice) {
        String id = notice.feedbackId() == null ? "" : " #" + notice.feedbackId();
        String type = notice.type() == null || notice.type().isBlank() ? "" : " — " + notice.type().trim();
        return ("Yeni müraciət" + id + type).replaceAll("[\\r\\n]+", " ");
    }

    static String body(Notice notice) {
        StringBuilder html = new StringBuilder();
        html.append("<p><b>Yeni müraciət</b></p><p>");
        row(html, "ID", notice.feedbackId() == null ? null : String.valueOf(notice.feedbackId()));
        row(html, "Type", notice.type());
        row(html, "Subject", notice.subject());
        row(html, "Rating", notice.rating() == null ? null : String.valueOf(notice.rating()));
        row(html, "Customer ID", notice.customerId() == null ? null : String.valueOf(notice.customerId()));
        row(html, "Phone", notice.phone());
        row(html, "Created", created(notice.createdAt()));
        row(html, "Photo", photoLabel(notice));
        html.append("</p>");
        html.append("<p><b>Description:</b><br/>").append(description(notice.description())).append("</p>");
        return html.toString();
    }

    private static void row(StringBuilder html, String label, String value) {
        html.append("<b>").append(label).append(":</b> ")
                .append(BookingCreatedMailService.escape(BookingCreatedMailService.shown(value)))
                .append("<br/>");
    }

    static String created(LocalDateTime createdAt) {
        String baku = AdminDateFormats.formatBaku(createdAt);
        return baku == null || baku.isBlank() ? null : baku;
    }

    static String photoLabel(Notice notice) {
        if (notice.photoBytes() == null || notice.photoBytes().length == 0) {
            return null;
        }
        return "əlavə olunub (" + photoName(notice) + ")";
    }

    static String photoName(Notice notice) {
        String raw = notice.photoFileName();
        if (raw == null || raw.isBlank()) {
            return "feedback-" + notice.feedbackId();
        }
        String name = raw.trim().replace("\\", "/");
        int slash = name.lastIndexOf('/');
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        if (name.isBlank() || name.contains("..")) {
            return "feedback-" + notice.feedbackId();
        }
        return name.length() > 255 ? name.substring(0, 255) : name;
    }

    static String description(String raw) {
        String shown = BookingCreatedMailService.shown(raw);
        if (DASH.equals(shown)) {
            return DASH;
        }
        return BookingCreatedMailService.escape(shown).replace("\r\n", "\n").replace("\n", "<br/>");
    }

    public record Notice(
            Long feedbackId,
            String type,
            String subject,
            String description,
            Integer rating,
            Long customerId,
            String phone,
            LocalDateTime createdAt,
            String photoFileName,
            byte[] photoBytes) {
    }
}
