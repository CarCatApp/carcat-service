package com.carland.carland_service.repository;

import com.carland.carland_service.entity.Booking;
import com.carland.carland_service.entity.Branch;
import com.carland.carland_service.entity.Calendar;
import com.carland.carland_service.entity.Car;
import com.carland.carland_service.entity.Customer;
import com.carland.carland_service.entity.Partner;
import com.carland.carland_service.entity.Range;
import com.carland.carland_service.service.AdminOpsFilters;
import com.carland.carland_service.service.StaffSlotTargets;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * tr: Super admin rezerv ve slot sorgusu. Partner ucuna dokunmaz.
 * en: Super-admin booking and slot query. Partner endpoints stay as they are.
 */
public final class AdminOpsSpec {

    private AdminOpsSpec() {
    }

    public static Specification<Booking> bookings(Collection<Long> branchIds, Collection<Long> partnerIds, String statusKey,
                                                  String ref, String vin, String plate, String firstName, String lastName,
                                                  String phone, LocalDate dateFrom, LocalDate dateTo) {
        return (root, query, cb) -> {
            Join<Booking, Branch> branch = root.join("branch", JoinType.LEFT);
            Join<Branch, Partner> partner = branch.join("partner", JoinType.LEFT);
            Join<Booking, Range> range = root.join("range", JoinType.LEFT);
            Join<Range, Calendar> calendar = range.join("calendar", JoinType.LEFT);
            List<Predicate> parts = new ArrayList<>();
            scope(parts, branch, partner, branchIds, partnerIds);
            if (AdminOpsFilters.hiddenList(statusKey)) {
                parts.add(cb.isTrue(root.get("staffHidden")));
            } else {
                parts.add(cb.or(cb.isNull(root.get("staffHidden")), cb.isFalse(root.get("staffHidden"))));
            }
            parts.add(root.get("status").in(AdminOpsFilters.statuses(statusKey)));
            like(parts, cb, cb.lower(root.get("ref")), AdminOpsFilters.likeNeedle(ref));
            like(parts, cb, cb.lower(root.get("vin")), AdminOpsFilters.likeNeedle(vin));
            if (dateFrom != null) {
                parts.add(cb.greaterThanOrEqualTo(calendar.get("day"), dateFrom));
            }
            if (dateTo != null) {
                parts.add(cb.lessThanOrEqualTo(calendar.get("day"), dateTo));
            }
            String plateNeedle = AdminOpsFilters.plateNeedle(plate);
            if (!plateNeedle.isEmpty()) {
                parts.add(cb.exists(plateMatch(query, cb, root, plateNeedle)));
            }
            String first = AdminOpsFilters.likeNeedle(firstName);
            if (!first.isEmpty()) {
                parts.add(cb.exists(customerLike(query, cb, root, "name", first)));
            }
            String last = AdminOpsFilters.likeNeedle(lastName);
            if (!last.isEmpty()) {
                parts.add(cb.exists(customerLike(query, cb, root, "surname", last)));
            }
            String phoneNeedle = AdminOpsFilters.phoneNeedle(phone);
            if (!phoneNeedle.isEmpty()) {
                parts.add(cb.exists(phoneMatch(query, cb, root, phoneNeedle)));
            }
            if (!count(query)) {
                query.orderBy(cb.desc(calendar.get("day")), cb.asc(range.get("start")), cb.asc(root.get("id")));
            }
            return cb.and(parts.toArray(Predicate[]::new));
        };
    }

    /** tr: O gün Bakü saatiyle açılmış rezervler. en: Bookings opened that day on the Baku clock. */
    public static Specification<Booking> arrivals(Collection<Long> branchIds, Collection<Long> partnerIds,
                                                  OffsetDateTime from, OffsetDateTime to) {
        return (root, query, cb) -> {
            Join<Booking, Branch> branch = root.join("branch", JoinType.LEFT);
            Join<Branch, Partner> partner = branch.join("partner", JoinType.LEFT);
            List<Predicate> parts = new ArrayList<>();
            scope(parts, branch, partner, branchIds, partnerIds);
            parts.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
            parts.add(cb.lessThan(root.get("createdAt"), to));
            if (!count(query)) {
                query.orderBy(cb.desc(root.get("createdAt")), cb.desc(root.get("id")));
            }
            return cb.and(parts.toArray(Predicate[]::new));
        };
    }

    public static Specification<Range> slots(Collection<Long> branchIds, Collection<Long> partnerIds,
                                             LocalDate day, String serviceKey) {
        return (root, query, cb) -> {
            Join<Range, Calendar> calendar = root.join("calendar", JoinType.LEFT);
            Join<Calendar, Branch> branch = calendar.join("branch", JoinType.LEFT);
            Join<Branch, Partner> partner = branch.join("partner", JoinType.LEFT);
            List<Predicate> parts = new ArrayList<>();
            parts.add(cb.equal(calendar.get("day"), day));
            parts.add(cb.isNotNull(root.get("slotTarget")));
            parts.add(cb.or(cb.isNull(root.get("status")), cb.notEqual(root.get("status"), "DELETED")));
            scope(parts, branch, partner, branchIds, partnerIds);
            if ("routine".equals(serviceKey)) {
                parts.add(root.get("slotTarget").in(StaffSlotTargets.PACKAGE, StaffSlotTargets.INDIVIDUAL));
            } else if ("repair".equals(serviceKey)) {
                parts.add(cb.equal(root.get("slotTarget"), StaffSlotTargets.REPAIR_INSPECTION));
            }
            if (!count(query)) {
                query.orderBy(
                        cb.asc(cb.lower(partner.get("name"))),
                        cb.asc(cb.lower(branch.get("name"))),
                        cb.asc(root.get("start")),
                        cb.asc(root.get("rangeId")));
            }
            return cb.and(parts.toArray(Predicate[]::new));
        };
    }

    private static void scope(List<Predicate> parts, Join<?, Branch> branch, Join<Branch, Partner> partner,
                              Collection<Long> branchIds, Collection<Long> partnerIds) {
        if (branchIds != null && !branchIds.isEmpty()) {
            parts.add(branch.get("id").in(branchIds));
        }
        if (partnerIds != null && !partnerIds.isEmpty()) {
            parts.add(partner.get("id").in(partnerIds));
        }
    }

    private static void like(List<Predicate> parts, CriteriaBuilder cb, Expression<String> field, String needle) {
        if (needle == null || needle.isEmpty()) {
            return;
        }
        parts.add(cb.like(field, "%" + needle + "%"));
    }

    private static boolean count(CriteriaQuery<?> query) {
        Class<?> type = query.getResultType();
        return type == Long.class || type == long.class;
    }

    private static Subquery<Long> plateMatch(CriteriaQuery<?> query, CriteriaBuilder cb, Root<Booking> booking, String needle) {
        Subquery<Long> sq = query.subquery(Long.class);
        Root<Car> car = sq.from(Car.class);
        Expression<String> plate = cb.coalesce(car.get("plateNumber"), "");
        plate = replace(cb, plate, "-");
        plate = replace(cb, plate, " ");
        plate = replace(cb, plate, ".");
        plate = replace(cb, plate, "\u00A0");
        sq.select(car.get("carId"));
        sq.where(
                cb.equal(car.get("carId"), booking.get("carId")),
                cb.like(cb.upper(plate), "%" + needle + "%"));
        return sq;
    }

    private static Subquery<Long> customerLike(CriteriaQuery<?> query, CriteriaBuilder cb, Root<Booking> booking,
                                               String field, String needle) {
        Subquery<Long> sq = query.subquery(Long.class);
        Root<Customer> customer = sq.from(Customer.class);
        sq.select(customer.get("userId"));
        sq.where(
                cb.equal(customer.get("userId"), booking.get("customerUserId")),
                cb.like(cb.lower(customer.get(field)), "%" + needle + "%"));
        return sq;
    }

    private static Subquery<Long> phoneMatch(CriteriaQuery<?> query, CriteriaBuilder cb, Root<Booking> booking, String needle) {
        Subquery<Long> sq = query.subquery(Long.class);
        Root<Customer> customer = sq.from(Customer.class);
        Expression<String> phone = cb.coalesce(customer.get("phoneNumber"), "");
        phone = replace(cb, phone, "-");
        phone = replace(cb, phone, " ");
        sq.select(customer.get("userId"));
        sq.where(
                cb.equal(customer.get("userId"), booking.get("customerUserId")),
                cb.like(cb.lower(phone), "%" + needle + "%"));
        return sq;
    }

    private static Expression<String> replace(CriteriaBuilder cb, Expression<String> value, String token) {
        return cb.function("replace", String.class, value, cb.literal(token), cb.literal(""));
    }
}
