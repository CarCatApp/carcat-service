package com.carland.carland_service.repository;

import com.carland.carland_service.entity.AppMaintenance;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * tr: Bakım satırı. Tabloda tek kayıt beklenir.
 * en: Maintenance row. One record is expected.
 */
@Repository
public interface AppMaintenanceRepository extends JpaRepository<AppMaintenance, Long> {

    Optional<AppMaintenance> findFirstByOrderByIdAsc();
}
