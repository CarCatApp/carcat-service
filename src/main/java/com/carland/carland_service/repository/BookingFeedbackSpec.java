package com.carland.carland_service.repository;

import com.carland.carland_service.entity.Booking;
import com.carland.carland_service.entity.BookingFeedback;
import com.carland.carland_service.entity.Customer;
import com.carland.carland_service.enums.BookingFeedbackVisibility;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * tr: Admin listesi. kind=rating yalnız puan, kind=note puan ve not. Boş kind hepsi.
 * en: Admin list. kind=rating is score only, kind=note is score and note. A blank kind is everything.
 */
public final class BookingFeedbackSpec {

    private BookingFeedbackSpec() {
    }

    public static Specification<BookingFeedback> filter(Long branchId, String kind, String name, String surname,
                                                        String phone, String vin) {
        return filter(branchId == null ? List.of() : List.of(branchId), List.of(), kind, name, surname, phone, vin);
    }

    /**
     * tr: Boş filial ve partner listesi bütün satırlardır. İkisi de doluysa kesişim.
     * en: Empty branch and partner lists mean every row. Both set is the intersection.
     */
    public static Specification<BookingFeedback> filter(Collection<Long> branchIds, Collection<Long> partnerIds,
                                                        String kind, String name, String surname,
                                                        String phone, String vin) {
        return (root, query, cb) -> {
            List<Predicate> parts = new ArrayList<>();
            if (branchIds != null && !branchIds.isEmpty()) {
                parts.add(root.get("branchId").in(branchIds));
            }
            if (partnerIds != null && !partnerIds.isEmpty()) {
                parts.add(root.get("partnerId").in(partnerIds));
            }
            String submitted = BookingFeedbackVisibility.SUBMITTED.apiValue();
            if ("rating".equals(kind)) {
                parts.add(cb.equal(root.get("visibilityStatus"), submitted));
                parts.add(cb.isNull(root.get("note")));
            } else if ("note".equals(kind)) {
                parts.add(cb.equal(root.get("visibilityStatus"), submitted));
                parts.add(cb.isNotNull(root.get("note")));
            }
            if (vin != null) {
                parts.add(cb.exists(vinMatch(query.subquery(Long.class), cb, root, vin)));
            }
            if (name != null) {
                parts.add(cb.exists(customerLike(query.subquery(Long.class), cb, root, "name", name)));
            }
            if (surname != null) {
                parts.add(cb.exists(customerLike(query.subquery(Long.class), cb, root, "surname", surname)));
            }
            if (phone != null) {
                parts.add(cb.exists(phoneMatch(query.subquery(Long.class), cb, root, phone)));
            }
            if (parts.isEmpty()) {
                return cb.conjunction();
            }
            return cb.and(parts.toArray(Predicate[]::new));
        };
    }

    private static Subquery<Long> vinMatch(Subquery<Long> sq, CriteriaBuilder cb,
                                           Root<BookingFeedback> root, String vin) {
        Root<Booking> booking = sq.from(Booking.class);
        sq.select(booking.get("id"));
        sq.where(
                cb.equal(booking.get("id"), root.get("bookingId")),
                cb.like(cb.upper(booking.get("vin")), likePattern(vin.toUpperCase(Locale.ROOT)), '\\'));
        return sq;
    }

    private static Subquery<Long> customerLike(Subquery<Long> sq, CriteriaBuilder cb,
                                               Root<BookingFeedback> root, String field, String needle) {
        Root<Customer> customer = sq.from(Customer.class);
        sq.select(customer.get("userId"));
        sq.where(
                cb.equal(customer.get("userId"), root.get("customerUserId")),
                cb.like(cb.lower(customer.get(field)), likePattern(needle.toLowerCase(Locale.ROOT)), '\\'));
        return sq;
    }

    private static Subquery<Long> phoneMatch(Subquery<Long> sq, CriteriaBuilder cb,
                                             Root<BookingFeedback> root, String phone) {
        Root<Customer> customer = sq.from(Customer.class);
        sq.select(customer.get("userId"));
        sq.where(
                cb.equal(customer.get("userId"), root.get("customerUserId")),
                cb.like(customer.get("phoneNumber"), likePattern(phone), '\\'));
        return sq;
    }

    private static String likePattern(String raw) {
        String escaped = raw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
