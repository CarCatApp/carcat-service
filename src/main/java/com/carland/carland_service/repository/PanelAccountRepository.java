package com.carland.carland_service.repository;

import com.carland.carland_service.entity.PanelAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PanelAccountRepository extends JpaRepository<PanelAccount, Long> {

    Optional<PanelAccount> findByEmailIgnoreCase(String email);

    Optional<PanelAccount> findFirstByRoleAndStatusOrderByIdAsc(String role, String status);
}
