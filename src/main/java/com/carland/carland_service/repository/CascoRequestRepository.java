package com.carland.carland_service.repository;

import com.carland.carland_service.entity.CascoRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/**
 * tr: Kasko sorğuları. Admin siyahısı Specification ilə süzülür. Redis yoxdur.
 * en: Casco requests. The admin list filters with a Specification. No Redis.
 */
public interface CascoRequestRepository extends JpaRepository<CascoRequest, Long>, JpaSpecificationExecutor<CascoRequest> {
}
