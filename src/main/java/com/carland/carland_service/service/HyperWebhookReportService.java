package com.carland.carland_service.service;

import com.carland.carland_service.entity.Booking;
import com.carland.carland_service.entity.Car;
import com.carland.carland_service.entity.Visit;
import com.carland.carland_service.enums.BookingStatus;
import com.carland.carland_service.enums.PartnerId;
import com.carland.carland_service.hyperreport.HyperWebhookReportPlan;
import com.carland.carland_service.hyperreport.HyperWebhookReportPlan.BookingIn;
import com.carland.carland_service.hyperreport.HyperWebhookReportPlan.BookingLine;
import com.carland.carland_service.hyperreport.HyperWebhookReportPlan.Mark;
import com.carland.carland_service.hyperreport.HyperWebhookReportPlan.Result;
import com.carland.carland_service.hyperreport.HyperWebhookReportPlan.WebhookIn;
import com.carland.carland_service.hyperreport.HyperWebhookReportPlan.Window;
import com.carland.carland_service.repository.BookingRepository;
import com.carland.carland_service.repository.CarRepository;
import com.carland.carland_service.repository.VisitRepository;
import com.carland.carland_service.util.PlateNumbers;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * tr: Hyper şöbəsində tamamlanmış bron ilə webhook POST-unu plaka və xidmət günü ilə tutuşdurur, mail atır.
 * en: Matches a completed Hyper-branch booking to a webhook POST by plate and service day, then mails it.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class HyperWebhookReportService {

    private static final ZoneId BAKU = ZoneId.of("Asia/Baku");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");

    private final Object lock = new Object();
    private final BookingRepository bookingRepository;
    private final VisitRepository visitRepository;
    private final CarRepository carRepository;
    private final MailService mailService;

    @Value("${carland.hyper-webhook-report.recipients:}")
    private String recipients;

    public void run() {
        synchronized (lock) {
            Window window = HyperWebhookReportPlan.window(ZonedDateTime.now(BAKU));
            Result result = HyperWebhookReportPlan.match(bookings(window), webhooks(window));
            String subject = subject(window, result);
            String html = html(window, result);
            int mailed = send(subject, html);
            log.info("hyper webhook report day={} completed={} arrived={} missing={} orphans={} mailed={}",
                    window.reportDay(), result.bookings().size(), result.arrived(), result.missing(),
                    result.orphans().size(), mailed);
        }
    }

    private List<BookingIn> bookings(Window window) {
        List<Booking> rows = bookingRepository.findCompletedForPartnerBetween(
                BookingStatus.COMPLETED.apiValue(),
                window.start().toOffsetDateTime(),
                window.end().toOffsetDateTime(),
                PartnerId.HYPER.getId());
        Map<Long, Car> cars = carsOf(rows);
        List<BookingIn> out = new ArrayList<>();
        for (Booking booking : rows) {
            Car car = booking.getCarId() == null ? null : cars.get(booking.getCarId());
            String plate = car == null ? null : car.getPlateNumber();
            OffsetDateTime completed = booking.getCompletedTime();
            LocalDateTime at = completed == null ? null : completed.atZoneSameInstant(BAKU).toLocalDateTime();
            out.add(new BookingIn(
                    booking.getId(),
                    plate,
                    booking.getVin(),
                    booking.getBranch() == null ? null : booking.getBranch().getName(),
                    booking.getRef(),
                    at,
                    at == null ? null : at.toLocalDate()));
        }
        return out;
    }

    private Map<Long, Car> carsOf(List<Booking> rows) {
        List<Long> ids = new ArrayList<>();
        for (Booking booking : rows) {
            if (booking.getCarId() != null) {
                ids.add(booking.getCarId());
            }
        }
        Map<Long, Car> cars = new HashMap<>();
        if (ids.isEmpty()) {
            return cars;
        }
        for (Car car : carRepository.findAllById(ids)) {
            cars.put(car.getCarId(), car);
        }
        return cars;
    }

    private List<WebhookIn> webhooks(Window window) {
        LocalDateTime from = window.start().withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
        LocalDateTime to = window.end().withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
        List<WebhookIn> out = new ArrayList<>();
        for (Visit visit : visitRepository.findArrivedOutsidePanel(from, to)) {
            if (!webhookPost(visit)) {
                continue;
            }
            Car car = visit.getCar();
            String plate = visit.getWebhookPlate();
            if (plate == null || plate.isBlank()) {
                plate = car == null ? null : car.getPlateNumber();
            }
            LocalDateTime arrived = baku(visit.getCreatedAt());
            String branch = visit.getDealer();
            if (branch == null || branch.isBlank()) {
                branch = visit.getServiceCenterName();
            }
            out.add(new WebhookIn(
                    visit.getId() == null ? 0L : visit.getId(),
                    plate,
                    car == null ? null : car.getVin(),
                    branch,
                    arrived,
                    visit.getLastServiceDate(),
                    visit.getFinalCostAmount()));
        }
        return out;
    }

    private static boolean webhookPost(Visit visit) {
        if (visit.getEditHistory() == null) {
            return false;
        }
        for (Map<String, Object> event : visit.getEditHistory()) {
            if (event != null && "CREATE".equals(String.valueOf(event.get("action")))) {
                return true;
            }
        }
        return false;
    }

    private static LocalDateTime baku(LocalDateTime stored) {
        if (stored == null) {
            return null;
        }
        return stored.atZone(ZoneId.systemDefault()).withZoneSameInstant(BAKU).toLocalDateTime();
    }

    private int send(String subject, String html) {
        List<String> to = recipients();
        if (to.isEmpty()) {
            log.warn("hyper webhook report has no recipients");
            return 0;
        }
        int mailed = 0;
        for (String address : to) {
            if (deliver(address, subject, html)) {
                mailed++;
            }
        }
        return mailed;
    }

    private boolean deliver(String address, String subject, String html) {
        try {
            mailService.sendPlainMail(address, subject, html);
            return true;
        } catch (RuntimeException first) {
            log.warn("hyper webhook report mail failed to={} error={}", address, first.getClass().getSimpleName());
            try {
                mailService.sendPlainMail(address, subject, html);
                return true;
            } catch (RuntimeException second) {
                log.warn("hyper webhook report mail retry failed to={} error={}", address, second.getClass().getSimpleName());
                return false;
            }
        }
    }

    private List<String> recipients() {
        List<String> to = new ArrayList<>();
        if (recipients == null || recipients.isBlank()) {
            return to;
        }
        for (String part : recipients.split(",")) {
            String address = part.trim();
            if (!address.isEmpty()) {
                to.add(address);
            }
        }
        return to;
    }

    private static String subject(Window window, Result result) {
        return "Hyper webhook nəzarəti — " + window.reportDay().format(DAY)
                + " — Tamamlanıb: " + result.bookings().size()
                + " · Webhook gəlib: " + result.arrived()
                + " · Gəlməyib: " + result.missing();
    }

    private static String html(Window window, Result result) {
        StringBuilder body = new StringBuilder();
        body.append("<div style=\"font-family:Arial,sans-serif;color:#111;background:#fff\">");
        body.append("<p><b>Xülasə</b></p><table cellpadding=\"6\" cellspacing=\"0\" border=\"1\" style=\"border-collapse:collapse\">");
        row(body, "Xidməti tamamlanmış avtomobil", Integer.toString(result.bookings().size()));
        row(body, "Webhook gəlib", Integer.toString(result.arrived()));
        row(body, "Webhook gəlməyib", Integer.toString(result.missing()));
        row(body, "Webhook gəlib, amma tamamlanmış bron yoxdur", Integer.toString(result.orphans().size()));
        body.append("</table>");
        if (result.bookings().isEmpty()) {
            body.append("<p>Bu dövrdə Hyper-də tamamlanmış xidmət yoxdur.</p>");
        } else {
            body.append("<p><b>Xidməti tamamlanmış avtomobillər</b></p>");
            body.append("<table cellpadding=\"6\" cellspacing=\"0\" border=\"1\" style=\"border-collapse:collapse\">");
            body.append("<tr><th>#</th><th>Nömrə</th><th>VIN</th><th>Filial</th><th>Bron kodu</th><th>Tamamlanma vaxtı</th><th>Webhook</th><th>Webhook vaxtı</th><th>Məbləğ (AZN)</th></tr>");
            int n = 1;
            for (BookingLine line : result.bookings()) {
                body.append("<tr><td>").append(n++).append("</td>")
                        .append(cell(showPlate(line.plate())))
                        .append(cell(line.vin()))
                        .append(cell(line.branch()))
                        .append(cell(line.ref()))
                        .append(cell(clock(line.completedAt())))
                        .append(cell(mark(line.mark())))
                        .append(cell(line.mark() == Mark.ARRIVED ? clock(line.webhookAt()) : "—"))
                        .append(cell(line.mark() == Mark.ARRIVED ? money(line.amount()) : "—"))
                        .append("</tr>");
            }
            body.append("</table>");
        }
        body.append("<p><b>Webhook gəlib, amma CarCat-da tamamlanmış bron yoxdur</b></p>");
        if (result.orphans().isEmpty()) {
            body.append("<p>—</p>");
        } else {
            body.append("<table cellpadding=\"6\" cellspacing=\"0\" border=\"1\" style=\"border-collapse:collapse\">");
            body.append("<tr><th>#</th><th>Nömrə</th><th>VIN</th><th>Filial</th><th>Webhook vaxtı</th><th>Məbləğ (AZN)</th></tr>");
            int n = 1;
            for (WebhookIn hook : result.orphans()) {
                body.append("<tr><td>").append(n++).append("</td>")
                        .append(cell(showPlate(PlateNumbers.key(hook.plate()))))
                        .append(cell(hook.vin()))
                        .append(cell(hook.branch()))
                        .append(cell(clock(hook.arrivedAt())))
                        .append(cell(money(hook.amount())))
                        .append("</tr>");
            }
            body.append("</table>");
        }
        body.append("</div>");
        return body.toString();
    }

    private static void row(StringBuilder body, String label, String value) {
        body.append("<tr><td>").append(escape(label)).append("</td><td>").append(escape(value)).append("</td></tr>");
    }

    private static String cell(String value) {
        return "<td>" + escape(value) + "</td>";
    }

    private static String mark(Mark mark) {
        return switch (mark) {
            case ARRIVED -> "Gəlib";
            case MISSING -> "Gəlməyib";
            case UNCHECKED -> "Yoxlanıla bilmədi";
        };
    }

    private static String showPlate(String key) {
        return key == null || key.isBlank() ? "—" : key;
    }

    private static String clock(LocalDateTime time) {
        return time == null ? "—" : time.format(CLOCK);
    }

    private static String money(BigDecimal amount) {
        if (amount == null) {
            return "—";
        }
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.US);
        return new DecimalFormat("0.00", symbols).format(amount);
    }

    private static String escape(String value) {
        if (value == null || value.isBlank()) {
            return "—";
        }
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
