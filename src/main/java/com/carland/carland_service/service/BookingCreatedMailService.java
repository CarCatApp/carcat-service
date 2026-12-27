package com.carland.carland_service.service;

import com.carland.carland_service.dto.booking.StaffBookingArrival;
import com.carland.carland_service.entity.Booking;
import com.carland.carland_service.entity.Car;
import com.carland.carland_service.entity.Color;
import com.carland.carland_service.entity.CommissionCustomerStatus;
import com.carland.carland_service.repository.BookingRepository;
import com.carland.carland_service.repository.CarRepository;
import com.carland.carland_service.repository.ColorRepository;
import com.carland.carland_service.repository.CommissionCustomerStatusRepository;
import com.carland.carland_service.service.commission.CommissionStatus;
import com.carland.carland_service.service.commission.CommissionVin;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * tr: Hər yeni rezervasiya commit olandan sonra eyni məktub sabit ünvanlara gedir. 10-cu filial əlavə bir qutuya da gedir. Brevo xətası rezervasiyanı geri almır.
 * en: After every new booking commits, the same letter goes to a fixed address list. Branch 10 also goes to one extra inbox. A Brevo failure does not undo the booking.
 */
@Service
@Slf4j
public class BookingCreatedMailService {

    static final String DEFAULT_RECIPIENTS =
            "azadisali@gmail.com,niftalizadeaziz@gmail.com,nemat.mirzayev@gmail.com,Nemat.Mirzayev@carcat.app";
    /** Bu filialın rezervasiyası dörd ünvana əlavə olaraq bu qutuya da gedir. */
    static final long BRANCH_EXTRA_ID = 10L;
    static final String BRANCH_EXTRA_EMAIL = "bayramovanarmin3@gmail.com";
    static final String DASH = "-";

    private final MailService mailService;
    private final List<String> recipients;
    private final BookingRepository bookingRepository;
    private final CarRepository carRepository;
    private final ColorRepository colorRepository;
    private final CommissionCustomerStatusRepository commissionCustomerStatusRepository;

    public BookingCreatedMailService(
            MailService mailService,
            @Value("${booking.notify.emails:" + DEFAULT_RECIPIENTS + "}") String emails,
            BookingRepository bookingRepository,
            CarRepository carRepository,
            ColorRepository colorRepository,
            CommissionCustomerStatusRepository commissionCustomerStatusRepository) {
        this.mailService = mailService;
        this.recipients = parse(emails);
        this.bookingRepository = bookingRepository;
        this.carRepository = carRepository;
        this.colorRepository = colorRepository;
        this.commissionCustomerStatusRepository = commissionCustomerStatusRepository;
    }

    /**
     * tr: Commitdən sonra çağrılır. Müştəri cavabını Brevo gözləmir.
     * en: Called after commit. The customer response does not wait for Brevo.
     */
    @Async
    public void send(StaffBookingArrival arrival) {
        if (arrival == null || arrival.getBookingId() == null) {
            return;
        }
        List<String> toList = recipientsOf(arrival);
        if (toList.isEmpty()) {
            return;
        }
        String subject = subject(arrival);
        String html = body(arrival, facts(arrival));
        for (String to : toList) {
            try {
                mailService.sendPlainMail(to, subject, html);
            } catch (Exception ex) {
                log.warn("BOOKING_CREATED_MAIL_FAIL | id={} ref={} to={} error={}",
                        arrival.getBookingId(), arrival.getRef(), to, ex.getClass().getSimpleName());
            }
        }
    }

    private List<String> recipientsOf(StaffBookingArrival arrival) {
        List<String> to = new ArrayList<>(recipients);
        if (arrival.getBranchId() != null
                && arrival.getBranchId() == BRANCH_EXTRA_ID
                && !to.contains(BRANCH_EXTRA_EMAIL)) {
            to.add(BRANCH_EXTRA_EMAIL);
        }
        return to;
    }

    static List<String> parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (String part : raw.split(",")) {
            String email = part == null ? "" : part.trim();
            if (!email.isEmpty() && !out.contains(email)) {
                out.add(email);
            }
        }
        return List.copyOf(out);
    }

    static String subject(StaffBookingArrival arrival) {
        String ref = arrival.getRef() == null || arrival.getRef().isBlank() ? "" : " " + arrival.getRef().trim();
        String branch = arrival.getBranchName() == null || arrival.getBranchName().isBlank()
                ? ""
                : " — " + arrival.getBranchName().trim();
        return ("Yeni rezervasiya" + ref + branch).replaceAll("[\\r\\n]+", " ");
    }

    MailFacts facts(StaffBookingArrival arrival) {
        Booking booking = arrival.getBookingId() == null
                ? null
                : bookingRepository.findById(arrival.getBookingId()).orElse(null);
        Car car = carOf(booking, arrival);
        String vin = firstText(
                arrival.getVin(),
                booking == null ? null : booking.getVin(),
                car == null ? null : car.getVin());
        return new MailFacts(
                customerType(vin),
                year(booking, car),
                color(booking, car),
                firstText(booking == null ? null : booking.getCarBodyType(), car == null ? null : car.getBodyType()),
                firstText(booking == null ? null : booking.getCarEngineType(), car == null ? null : car.getEngineType()),
                volume(booking, car),
                car == null ? null : text(car.getTransmissionType()),
                mileage(booking, car),
                extra(car == null ? null : car.getDriveType()),
                extra(car == null ? null : car.getTransmissionVariant()),
                timingBelt(car == null ? null : car.getTimingBeltChoice()));
    }

    private Car carOf(Booking booking, StaffBookingArrival arrival) {
        if (booking != null && booking.getCarId() != null) {
            Car byId = carRepository.findByCarId(booking.getCarId());
            if (byId != null) {
                return byId;
            }
        }
        String vin = firstText(arrival.getVin(), booking == null ? null : booking.getVin());
        return vin == null ? null : carRepository.findByVin(vin);
    }

    /**
     * tr: Partner paneldəki VIN cədvəli. Sətir yoxdursa —.
     * en: Same VIN table the partner panel reads. Missing row → —.
     */
    private String customerType(String vin) {
        String key = CommissionVin.normalize(vin);
        if (key == null) {
            return DASH;
        }
        CommissionCustomerStatus row = commissionCustomerStatusRepository.findByVin(key).orElse(null);
        if (row == null || !CommissionStatus.known(row.getStatus())) {
            return DASH;
        }
        return customerTypeLabel(row.getStatus());
    }

    static String customerTypeLabel(String status) {
        if (CommissionStatus.NEW.equals(status)) {
            return "Yeni müştəri";
        }
        if (CommissionStatus.OLD.equals(status)) {
            return "Təkrar müştəri";
        }
        if (CommissionStatus.REACTIVATED.equals(status)) {
            return "Geri qazanılmış müştəri";
        }
        if (CommissionStatus.FAILED.equals(status)) {
            return "Müştəri tipi məlum deyil";
        }
        return DASH;
    }

    private String year(Booking booking, Car car) {
        Integer value = booking != null && booking.getCarModelYear() != null
                ? booking.getCarModelYear()
                : (car == null ? null : car.getModelYear());
        return value == null ? null : String.valueOf(value);
    }

    private String color(Booking booking, Car car) {
        String snap = booking == null ? null : text(booking.getCarColor());
        if (snap != null) {
            return snap;
        }
        if (car == null) {
            return null;
        }
        if (car.getColorId() == null) {
            return text(car.getIddaColor());
        }
        Color color = colorRepository.findByColorId(car.getColorId());
        return color == null ? null : text(color.nameForLang("az"));
    }

    private String volume(Booking booking, Car car) {
        Integer value = booking != null && booking.getCarEngineVolume() != null
                ? booking.getCarEngineVolume()
                : (car == null ? null : car.getEngineVolume());
        return value == null ? null : value + " sm³";
    }

    private String mileage(Booking booking, Car car) {
        Long km = booking != null && booking.getCarMileage() != null
                ? booking.getCarMileage()
                : (car == null ? null : car.getMileage());
        Long mile = booking != null && booking.getCarMileageMile() != null
                ? booking.getCarMileageMile()
                : (car == null ? null : car.getMileageMile());
        String unit = car == null ? null : car.getAddCarMileageUnit();
        if (unit != null && "MILE".equalsIgnoreCase(unit.trim()) && mile != null) {
            return mile + " mil";
        }
        if (km != null) {
            return km + " km";
        }
        if (mile != null) {
            return mile + " mil";
        }
        return null;
    }

    static String timingBelt(String raw) {
        String value = extra(raw);
        if (value == null) {
            return null;
        }
        return switch (value.toUpperCase()) {
            case "BELT" -> "Kəmər";
            case "CHAIN" -> "Zəncir";
            default -> value;
        };
    }

    static String body(StaffBookingArrival arrival, MailFacts facts) {
        MailFacts car = facts == null ? MailFacts.empty() : facts;
        StringBuilder html = new StringBuilder();
        html.append("<p><b>Yeni rezervasiya</b></p><p>");
        row(html, "Referans", arrival.getRef());
        row(html, "Partnyor", arrival.getPartnerName());
        row(html, "Filial", arrival.getBranchName());
        row(html, "Tarix", arrival.getDay());
        row(html, "Saat", clock(arrival));
        row(html, "Status", statusLabel(arrival.getStatus()));
        row(html, "Rejim", modeLabel(arrival.getBookingMode()));
        row(html, "Müştəri", arrival.getCustomerName());
        row(html, "Müştəri növü", car.customerType());
        row(html, "Telefon", arrival.getPhone());
        row(html, "Avtomobil", carName(arrival));
        row(html, "Nömrə nişanı", arrival.getPlateNumber());
        row(html, "Şassi", arrival.getVin());
        row(html, "Buraxılış ili", car.year());
        row(html, "Rəng", car.color());
        row(html, "Ban növü", car.bodyType());
        row(html, "Yanacaq növü", car.fuel());
        row(html, "Mühərrik həcmi", car.engineVolume());
        row(html, "Sürətlər qutusu", car.transmission());
        row(html, "Yürüş", car.mileage());
        extraRow(html, "Çəkiş tipi", car.driveType());
        extraRow(html, "Transmissiya variantı", car.transmissionVariant());
        extraRow(html, "Qaz paylama", car.timingBelt());
        row(html, "Paket", packageLine(arrival));
        row(html, "Xidmətlər", services(arrival));
        row(html, "Qeyd", arrival.getIssue());
        row(html, "Qiymət", price(arrival.getPriceMin(), arrival.getPriceMax()));
        html.append("</p>");
        return html.toString();
    }

    private static void row(StringBuilder html, String label, String value) {
        html.append("<b>").append(label).append(":</b> ").append(escape(shown(value))).append("<br/>");
    }

    /** Sistemdə dolu olan əlavə texniki sahə. Boşdursa sətir yoxdur. */
    private static void extraRow(StringBuilder html, String label, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        row(html, label, value);
    }

    static String shown(String value) {
        if (value == null) {
            return DASH;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty() || "null".equalsIgnoreCase(trimmed)) {
            return DASH;
        }
        return trimmed;
    }

    private static String clock(StaffBookingArrival arrival) {
        String start = arrival.getStart();
        String end = arrival.getEnd();
        if (start == null || start.isBlank()) {
            return end;
        }
        if (end == null || end.isBlank()) {
            return start;
        }
        return start.trim() + "–" + end.trim();
    }

    private static String carName(StaffBookingArrival arrival) {
        String brand = arrival.getBrand() == null ? "" : arrival.getBrand().trim();
        String model = arrival.getModel() == null ? "" : arrival.getModel().trim();
        String both = (brand + " " + model).trim();
        return both.isEmpty() ? null : both;
    }

    private static String services(StaffBookingArrival arrival) {
        if (arrival.getServiceNames() == null || arrival.getServiceNames().isEmpty()) {
            return null;
        }
        List<String> names = new ArrayList<>();
        for (String name : arrival.getServiceNames()) {
            if (name != null && !name.isBlank()) {
                names.add(name.trim());
            }
        }
        return names.isEmpty() ? null : String.join(", ", names);
    }

    private static String packageLine(StaffBookingArrival arrival) {
        if (arrival.getPackageName() == null || arrival.getPackageName().isBlank()) {
            return null;
        }
        String money = money(arrival.getPackagePrice());
        if (money == null) {
            return arrival.getPackageName().trim();
        }
        return arrival.getPackageName().trim() + " — " + money;
    }

    private static String price(Integer min, Integer max) {
        String left = money(min);
        String right = money(max);
        if (left == null) {
            return right;
        }
        if (right == null || left.equals(right)) {
            return left;
        }
        return left + " – " + right;
    }

    /** Qəpik → 40.00 AZN. Saat yox, pul. */
    static String money(Integer qepik) {
        if (qepik == null) {
            return null;
        }
        int abs = Math.abs(qepik);
        String sign = qepik < 0 ? "-" : "";
        return sign + (abs / 100) + "." + String.format("%02d", abs % 100) + " AZN";
    }

    static String statusLabel(String status) {
        if (status == null) {
            return null;
        }
        return switch (status.trim()) {
            case "pending" -> "Təsdiq gözləyir";
            case "auto_accepted" -> "Avtomatik qəbul";
            default -> status.trim();
        };
    }

    static String modeLabel(String mode) {
        if (mode == null) {
            return null;
        }
        return switch (mode.trim()) {
            case "instant" -> "Ani";
            case "approval" -> "Təsdiqli";
            default -> mode.trim();
        };
    }

    static String escape(String raw) {
        return raw.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private static String firstText(String... values) {
        if (values == null) {
            return null;
        }
        for (String value : values) {
            String text = text(value);
            if (text != null) {
                return text;
            }
        }
        return null;
    }

    private static String text(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty() || "null".equalsIgnoreCase(trimmed)) {
            return null;
        }
        return trimmed;
    }

    private static String extra(String value) {
        return text(value);
    }

    record MailFacts(
            String customerType,
            String year,
            String color,
            String bodyType,
            String fuel,
            String engineVolume,
            String transmission,
            String mileage,
            String driveType,
            String transmissionVariant,
            String timingBelt) {
        static MailFacts empty() {
            return new MailFacts(DASH, null, null, null, null, null, null, null, null, null, null);
        }
    }
}
