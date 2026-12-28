package com.carland.carland_service.service;

import com.carland.carland_service.entity.Booking;
import com.carland.carland_service.entity.BookingFeedback;
import com.carland.carland_service.entity.Branch;
import com.carland.carland_service.entity.Customer;
import com.carland.carland_service.entity.Partner;
import com.carland.carland_service.enums.BookingFeedbackVisibility;
import com.carland.carland_service.repository.BookingFeedbackRepository;
import com.carland.carland_service.repository.BookingRepository;
import com.carland.carland_service.repository.BranchRepository;
import com.carland.carland_service.repository.CustomerRepository;
import com.carland.carland_service.repository.PartnerRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * tr: Müştəri booking feedback-ə puan/not göndərəndə və ya X basanda eyni məktub
 *     yeni rezervasiya siyahısına gedir. seen mail açmır. Brevo xətası cavabı geri almır.
 * en: When the customer submits a score/note or presses X, the same letter goes to the
 *     new-booking address list. seen sends nothing. A Brevo failure does not undo the answer.
 */
@Service
@Slf4j
public class BookingFeedbackMailService {

    private final MailService mailService;
    private final List<String> recipients;
    private final BookingFeedbackRepository feedbackRepository;
    private final BookingRepository bookingRepository;
    private final BranchRepository branchRepository;
    private final PartnerRepository partnerRepository;
    private final CustomerRepository customerRepository;

    public BookingFeedbackMailService(
            MailService mailService,
            @Value("${booking.notify.emails:" + BookingCreatedMailService.DEFAULT_RECIPIENTS + "}") String emails,
            BookingFeedbackRepository feedbackRepository,
            BookingRepository bookingRepository,
            BranchRepository branchRepository,
            PartnerRepository partnerRepository,
            CustomerRepository customerRepository) {
        this.mailService = mailService;
        this.recipients = BookingCreatedMailService.parse(emails);
        this.feedbackRepository = feedbackRepository;
        this.bookingRepository = bookingRepository;
        this.branchRepository = branchRepository;
        this.partnerRepository = partnerRepository;
        this.customerRepository = customerRepository;
    }

    /**
     * tr: Commitdən sonra çağrılır. Müştəri cavabını Brevo gözləmir.
     * en: Called after commit. The customer response does not wait for Brevo.
     */
    @Async
    public void send(Long feedbackId) {
        if (feedbackId == null || recipients.isEmpty()) {
            return;
        }
        BookingFeedback row = feedbackRepository.findById(feedbackId).orElse(null);
        if (row == null || !closed(row.getVisibilityStatus())) {
            return;
        }
        Notice notice = notice(row);
        String subject = subject(notice);
        String html = body(notice);
        for (String to : recipients) {
            try {
                mailService.sendPlainMail(to, subject, html);
            } catch (Exception ex) {
                log.warn("BOOKING_FEEDBACK_MAIL_FAIL | id={} status={} to={} error={}",
                        feedbackId, row.getVisibilityStatus(), to, ex.getClass().getSimpleName());
            }
        }
    }

    static boolean closed(String status) {
        return BookingFeedbackVisibility.is(status, BookingFeedbackVisibility.SUBMITTED)
                || BookingFeedbackVisibility.is(status, BookingFeedbackVisibility.REJECTED);
    }

    Notice notice(BookingFeedback row) {
        Booking booking = row.getBookingId() == null
                ? null
                : bookingRepository.findById(row.getBookingId()).orElse(null);
        Branch branch = row.getBranchId() == null
                ? null
                : branchRepository.findById(row.getBranchId()).orElse(null);
        Partner partner = row.getPartnerId() == null
                ? (branch == null ? null : branch.getPartner())
                : partnerRepository.findById(row.getPartnerId()).orElse(null);
        Customer customer = row.getCustomerUserId() == null
                ? null
                : customerRepository.findByUserId(row.getCustomerUserId());
        return new Notice(
                row.getId(),
                row.getVisibilityStatus(),
                row.getRating(),
                row.getNote(),
                booking == null ? null : booking.getRef(),
                booking == null ? null : booking.getVin(),
                branch == null ? null : branch.getName(),
                partner == null ? null : partner.getName(),
                customerName(customer),
                customer == null ? null : customer.getPhoneNumber(),
                BookingFeedbackService.panelClock(row.getReactedAt()));
    }

    static String subject(Notice notice) {
        String ref = notice.ref() == null || notice.ref().isBlank() ? "" : " " + notice.ref().trim();
        String tail = BookingFeedbackVisibility.is(notice.status(), BookingFeedbackVisibility.REJECTED)
                ? " — X"
                : (notice.rating() == null ? "" : " — " + notice.rating());
        return ("Rezervasiya feedback" + ref + tail).replaceAll("[\\r\\n]+", " ");
    }

    static String body(Notice notice) {
        StringBuilder html = new StringBuilder();
        html.append("<p><b>Rezervasiya feedback</b></p><p>");
        row(html, "ID", notice.feedbackId() == null ? null : String.valueOf(notice.feedbackId()));
        row(html, "Status", statusLabel(notice.status()));
        row(html, "Rating", notice.rating() == null ? null : String.valueOf(notice.rating()));
        row(html, "Booking", notice.ref());
        row(html, "Branch", notice.branchName());
        row(html, "Partner", notice.partnerName());
        row(html, "Customer", notice.customerName());
        row(html, "Phone", notice.phone());
        row(html, "VIN", notice.vin());
        row(html, "Answered", notice.answeredAt());
        html.append("</p>");
        html.append("<p><b>Note:</b><br/>").append(note(notice.note())).append("</p>");
        return html.toString();
    }

    static String statusLabel(String status) {
        if (BookingFeedbackVisibility.is(status, BookingFeedbackVisibility.REJECTED)) {
            return "X basıldı";
        }
        if (BookingFeedbackVisibility.is(status, BookingFeedbackVisibility.SUBMITTED)) {
            return "Puan verildi";
        }
        return status;
    }

    private static void row(StringBuilder html, String label, String value) {
        html.append("<b>").append(label).append(":</b> ")
                .append(BookingCreatedMailService.escape(BookingCreatedMailService.shown(value)))
                .append("<br/>");
    }

    static String note(String raw) {
        String shown = BookingCreatedMailService.shown(raw);
        if (BookingCreatedMailService.DASH.equals(shown)) {
            return BookingCreatedMailService.DASH;
        }
        return BookingCreatedMailService.escape(shown).replace("\r\n", "\n").replace("\n", "<br/>");
    }

    private static String customerName(Customer customer) {
        if (customer == null) {
            return null;
        }
        String name = customer.getName() == null ? "" : customer.getName().trim();
        String surname = customer.getSurname() == null ? "" : customer.getSurname().trim();
        String joined = (name + " " + surname).trim();
        return joined.isEmpty() ? null : joined;
    }

    record Notice(
            Long feedbackId,
            String status,
            Integer rating,
            String note,
            String ref,
            String vin,
            String branchName,
            String partnerName,
            String customerName,
            String phone,
            String answeredAt) {
    }
}
