package com.carland.carland_service.repository;

import com.carland.carland_service.entity.PanelAudit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface PanelAuditRepository extends JpaRepository<PanelAudit, Long>, JpaSpecificationExecutor<PanelAudit> {
}
