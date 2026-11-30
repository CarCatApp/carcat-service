package com.carland.carland_service.test_sima_idda.service;

import com.carland.carland_service.idda.IddaPlateCheckMailService;
import com.carland.carland_service.service.MailService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * tr: Yalnız SIMA'ya hiç cevap gelmediğinde, IDDA plaka mektubu ile aynı adreslere gider.
 *     SIMA'nın kodlu cevabı ve yerel limit mektup açmaz. Brevo hatası KYC cevabını geri almaz.
 *     Saat, kayıttaki Asia/Baku yerel saatidir, 24 saat.
 * en: Sent only when SIMA never answered, to the same addresses as the IDDA plate mail.
 *     A coded SIMA answer and a local limit send nothing. A Brevo failure does not undo the KYC response.
 *     The clock is the row's Asia/Baku local time, 24-hour.
 */
@Service
@Slf4j
public class SimaUnreachableMailService {

    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private final MailService mailService;

    public SimaUnreachableMailService(MailService mailService) {
        this.mailService = mailService;
    }

    @Async
    public void send(Long userId, String channel, LocalDateTime createdAt) {
        String subject = "SIMA — bağlantı yoxdur";
        String html = body(userId, channel, createdAt);
        for (String to : IddaPlateCheckMailService.RECIPIENTS) {
            try {
                mailService.sendPlainMail(to, subject, html);
            } catch (Exception ex) {
                log.warn("SIMA_UNREACHABLE_MAIL_FAIL | userId={} to={} error={}",
                        userId, to, ex.getClass().getSimpleName());
            }
        }
    }

    static String body(Long userId, String channel, LocalDateTime createdAt) {
        StringBuilder html = new StringBuilder();
        html.append("<p><b>SIMA-ya bağlantı qurulmadı</b></p><p>");
        row(html, "İstifadəçi", userId == null ? null : Long.toString(userId));
        row(html, "Kanal", channel);
        row(html, "Vaxt", createdAt == null ? null : createdAt.format(CLOCK));
        html.append("<b>Səbəb:</b> SIMA cavab vermədi");
        html.append("</p>");
        return html.toString();
    }

    private static void row(StringBuilder html, String label, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        html.append("<b>").append(label).append(":</b> ")
                .append(escape(value))
                .append("<br/>");
    }

    private static String escape(String raw) {
        return raw.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}
