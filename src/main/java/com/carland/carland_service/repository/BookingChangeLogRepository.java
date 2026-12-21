package com.carland.carland_service.repository;

import com.carland.carland_service.entity.BookingChangeLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface BookingChangeLogRepository extends JpaRepository<BookingChangeLog, Long> {

    List<BookingChangeLog> findByBookingIdOrderByChangedAtAscIdAsc(Long bookingId);
}
