package com.carland.carland_service.service;

import com.carland.carland_service.dto.response.VisitHistoryItemResponse;
import com.carland.carland_service.dto.response.VisitPartResponse;
import com.carland.carland_service.dto.response.VisitServiceLineResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * tr: Kasko sorğusu məktubu. Ünvanlar kodda sabitdir; env oxunmur. Pasha API yoxdur.
 *     Ən azı bir ünvan qəbul edərsə true. Saat Asia/Baku, 24 saat.
 * en: Casco request letter. Addresses are fixed in code; env is not read. There is no Pasha API.
 *     True when at least one address accepts. Clock is Asia/Baku, 24-hour.
 */
@Service
@Slf4j
public class CascoRequestMailService {

    public static final List<String> RECIPIENTS = List.of(
            "Nemat.Mirzayev@carcat.app",
            "jeyhun.abdullayev@carcat.app",
            "azad.isali@carcat.app",
            "niftalizadeaziz@gmail.com",
            "beshirov.ismayil@gmail.com"
    );

    static final String DASH = "-";
    private static final ZoneId BAKU = ZoneId.of("Asia/Baku");
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private final MailService mailService;

    public CascoRequestMailService(MailService mailService) {
        this.mailService = mailService;
    }

    /**
     * tr: Hər ünvana eyni məktub. Birinin xətası digərini dayandırmır.
     * en: The same letter to every address. One failure does not stop the rest.
     */
    public boolean send(Notice notice) {
        if (notice == null || notice.requestId() == null) {
            return false;
        }
        String subject = subject(notice);
        String html = body(notice);
        int ok = 0;
        for (String to : RECIPIENTS) {
            try {
                mailService.sendPlainMail(to, subject, html);
                ok++;
            } catch (Exception ex) {
                log.warn("CASCO_MAIL_FAIL | id={} to={} error={}",
                        notice.requestId(), to, ex.getClass().getSimpleName());
            }
        }
        return ok > 0;
    }

    static String subject(Notice notice) {
        String plate = text(notice.plate());
        String platePart = plate == null ? "" : " — " + plate;
        return ("Kasko sorğusu #" + notice.requestId() + platePart).replaceAll("[\\r\\n]+", " ");
    }

    static String body(Notice notice) {
        StringBuilder html = new StringBuilder();
        html.append("<p><b>Kasko yenilənməsi sorğusu</b></p><p>");
        row(html, "Sorğu ID", notice.requestId() == null ? null : String.valueOf(notice.requestId()));
        row(html, "Növ", "Kasko yenilənməsi");
        row(html, "Tarix və saat", clock(notice.createdAt()));
        html.append("</p><p><b>Müştəri</b></p><p>");
        row(html, "Ad", notice.customerName());
        row(html, "Soyad", notice.customerSurname());
        row(html, "Mobil", notice.phone());
        row(html, "E-mail", notice.mail());
        row(html, "FIN", notice.pin());
        row(html, "Cins", notice.gender());
        row(html, "Müştəri ID", notice.customerUserId() == null ? null : String.valueOf(notice.customerUserId()));
        html.append("</p><p><b>Avtomobil</b></p><p>");
        row(html, "Nömrə nişanı", notice.plate());
        row(html, "VIN", notice.vin());
        row(html, "Marka", notice.brand());
        row(html, "Model", notice.model());
        row(html, "Buraxılış ili", notice.year());
        row(html, "Rəng", notice.color());
        row(html, "Yanacaq / mühərrik", notice.engineType());
        row(html, "Mühərrik həcmi", notice.engineVolume());
        row(html, "Sürətlər qutusu", notice.transmission());
        row(html, "Ban növü", notice.bodyType());
        row(html, "Yürüş", notice.mileage());
        extra(html, "Çəkiş tipi", notice.driveType());
        extra(html, "Transmissiya variantı", notice.transmissionVariant());
        extra(html, "Qaz paylama", notice.timingBelt());
        html.append("</p><p><b>Servis tarixçəsi</b></p>");
        html.append(history(notice.visits()));
        return html.toString();
    }

    static String clock(LocalDateTime createdAt) {
        if (createdAt == null) {
            return DASH;
        }
        return createdAt.atZone(ZoneId.systemDefault()).withZoneSameInstant(BAKU).format(CLOCK);
    }

    private static String history(List<VisitHistoryItemResponse> visits) {
        if (visits == null || visits.isEmpty()) {
            return "<p>Servis tarixçəsi yoxdur</p>";
        }
        StringBuilder html = new StringBuilder();
        html.append("<ul>");
        for (VisitHistoryItemResponse visit : visits) {
            if (visit == null) {
                continue;
            }
            html.append("<li>");
            html.append(escape(visitLine(visit)));
            html.append("</li>");
        }
        html.append("</ul>");
        return html.toString();
    }

    static String visitLine(VisitHistoryItemResponse visit) {
        List<String> bits = new ArrayList<>();
        bits.add(day(visit.getDate()));
        String place = first(visit.getBranchName(), visit.getServiceCenterName(), visit.getDealer());
        if (place != null) {
            bits.add(place);
        }
        if (visit.getMileage() != null) {
            bits.add(visit.getMileage() + " km");
        }
        String work = work(visit);
        if (work != null) {
            bits.add(work);
        }
        return String.join(" — ", bits);
    }

    private static String work(VisitHistoryItemResponse visit) {
        List<String> names = new ArrayList<>();
        if (visit.getServices() != null) {
            for (VisitServiceLineResponse line : visit.getServices()) {
                if (line != null && text(line.getServiceName()) != null) {
                    names.add(line.getServiceName().trim());
                }
            }
        }
        if (visit.getParts() != null) {
            for (VisitPartResponse part : visit.getParts()) {
                if (part != null && text(part.getName()) != null) {
                    names.add(part.getName().trim());
                }
            }
        }
        if (text(visit.getPackageName()) != null) {
            names.add(0, visit.getPackageName().trim());
        }
        return names.isEmpty() ? null : String.join(", ", names);
    }

    private static String day(LocalDate date) {
        return date == null ? DASH : date.format(DAY);
    }

    private static void row(StringBuilder html, String label, String value) {
        html.append("<b>").append(label).append(":</b> ").append(escape(shown(value))).append("<br/>");
    }

    private static void extra(StringBuilder html, String label, String value) {
        if (text(value) == null) {
            return;
        }
        row(html, label, value);
    }

    private static String shown(String value) {
        String trimmed = text(value);
        return trimmed == null ? DASH : trimmed;
    }

    static String text(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty() || "null".equalsIgnoreCase(trimmed)) {
            return null;
        }
        return trimmed;
    }

    private static String first(String... values) {
        if (values == null) {
            return null;
        }
        for (String value : values) {
            String trimmed = text(value);
            if (trimmed != null) {
                return trimmed;
            }
        }
        return null;
    }

    static String escape(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    public record Notice(
            Long requestId,
            LocalDateTime createdAt,
            Long customerUserId,
            String customerName,
            String customerSurname,
            String phone,
            String mail,
            String pin,
            String gender,
            String plate,
            String vin,
            String brand,
            String model,
            String year,
            String color,
            String engineType,
            String engineVolume,
            String transmission,
            String bodyType,
            String mileage,
            String driveType,
            String transmissionVariant,
            String timingBelt,
            List<VisitHistoryItemResponse> visits
    ) {
    }
}
