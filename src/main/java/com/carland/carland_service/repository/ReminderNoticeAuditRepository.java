package com.carland.carland_service.repository;

import com.carland.carland_service.entity.ReminderNoticeAudit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ReminderNoticeAuditRepository extends JpaRepository<ReminderNoticeAudit, Long> {

    List<ReminderNoticeAudit> findTop40ByOrderByIdDesc();
}
