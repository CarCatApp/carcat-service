package com.carland.carland_service.service;

import com.carland.carland_service.entity.Booking;
import com.carland.carland_service.entity.BookingFeedback;
import com.carland.carland_service.entity.Branch;
import com.carland.carland_service.entity.Customer;
import com.carland.carland_service.entity.Partner;
import com.carland.carland_service.entity.Range;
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
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * tr: Müştəri booking feedback-ə puan/not göndərəndə və ya X basanda eyni məktub
 *     yeni rezervasiya siyahısına gedir. sent və seen mail açmır. Brevo xətası cavabı geri almır.
 *     Məktub admin Booking feedbacks cədvəlinin başlıqlarını daşıyır.
 * en: When the customer submits a score/note or presses X, the same letter goes to the
 *     new-booking address list. sent and seen send nothing. A Brevo failure does not undo the answer.
 *     The letter carries the admin Booking feedbacks table headings.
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
    @Transactional(readOnly = true)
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
        Range range = booking == null ? null : booking.getRange();
        return new Notice(
                row.getId(),
                row.getVisibilityStatus(),
                row.getRating(),
                row.getNote(),
                booking == null ? null : booking.getRef(),
                BookingFeedbackService.panelClock(range == null ? null : range.getStart()),
                BookingFeedbackService.panelClock(booking == null ? null : booking.getCompletedTime()),
                BookingFeedbackService.panelClock(row.getReactedAt()),
                branch == null ? null : branch.getName(),
                partner == null ? null : partner.getName(),
                customer == null ? null : customer.getName(),
                customer == null ? null : customer.getSurname(),
                customer == null ? null : customer.getPhoneNumber(),
                booking == null ? null : booking.getVin());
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
        row(html, "Status", notice.status());
        row(html, "Rating", notice.rating() == null ? null : String.valueOf(notice.rating()));
        html.append("<b>Note:</b><br/>").append(note(notice.note())).append("<br/>");
        row(html, "Booking", notice.ref());
        row(html, "Appointment", notice.appointment());
        row(html, "Completed", notice.completedAt());
        row(html, "Answered", notice.answeredAt());
        row(html, "Branch", notice.branchName());
        row(html, "Partner", notice.partnerName());
        row(html, "Name", notice.name());
        row(html, "Surname", notice.surname());
        row(html, "Phone", notice.phone());
        row(html, "VIN", notice.vin());
        html.append("</p>");
        return html.toString();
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

    record Notice(
            Long feedbackId,
            String status,
            Integer rating,
            String note,
            String ref,
            String appointment,
            String completedAt,
            String answeredAt,
            String branchName,
            String partnerName,
            String name,
            String surname,
            String phone,
            String vin) {
    }
}
