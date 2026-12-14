package com.carland.carland_service.repository;

import com.carland.carland_service.entity.ReminderNoticeSend;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;

public interface ReminderNoticeSendRepository extends JpaRepository<ReminderNoticeSend, Long> {

    boolean existsByCarIdAndPercentageIdAndKindAndCycleKeyAndStatus(
            Long carId, Long percentageId, String kind, String cycleKey, String status);

    @Modifying
    @Query("""
            DELETE FROM ReminderNoticeSend s
            WHERE s.percentageId = :percentageId
              AND s.kind IN :kinds
            """)
    int deleteByPercentageIdAndKindIn(
            @Param("percentageId") Long percentageId,
            @Param("kinds") Collection<String> kinds);
}
