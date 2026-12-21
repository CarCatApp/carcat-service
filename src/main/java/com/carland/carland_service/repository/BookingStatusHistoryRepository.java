package com.carland.carland_service.repository;

import com.carland.carland_service.entity.BookingStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface BookingStatusHistoryRepository extends JpaRepository<BookingStatusHistory, Long> {

    List<BookingStatusHistory> findByBookingIdOrderByChangedAtAscIdAsc(Long bookingId);

    List<BookingStatusHistory> findByBookingIdInOrderByChangedAtAscIdAsc(Collection<Long> bookingIds);
}
