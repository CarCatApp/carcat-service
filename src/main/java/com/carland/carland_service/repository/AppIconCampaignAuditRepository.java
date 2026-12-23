package com.carland.carland_service.repository;

import com.carland.carland_service.entity.AppIconCampaignAudit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface AppIconCampaignAuditRepository extends JpaRepository<AppIconCampaignAudit, Long> {
}
