package com.carland.carland_service.repository;

import com.carland.carland_service.entity.ReminderNoticeSend;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReminderNoticeSendRepository extends JpaRepository<ReminderNoticeSend, Long> {

    boolean existsByCarIdAndPercentageIdAndKindAndCycleKey(
            Long carId, Long percentageId, String kind, String cycleKey);
}
