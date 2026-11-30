package com.carland.carland_service.repository;

import com.carland.carland_service.entity.BookingFeedback;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface BookingFeedbackRepository extends JpaRepository<BookingFeedback, Long>,
        JpaSpecificationExecutor<BookingFeedback> {

    Optional<BookingFeedback> findByBookingId(Long bookingId);

    List<BookingFeedback> findByBookingIdIn(Collection<Long> bookingIds);

    List<BookingFeedback> findByBranchIdAndVisibilityStatus(Long branchId, String visibilityStatus);

    List<BookingFeedback> findByPartnerIdAndVisibilityStatus(Long partnerId, String visibilityStatus);
}
