package com.carland.carland_service.repository;

import com.carland.carland_service.entity.PanelAccountOtp;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PanelAccountOtpRepository extends JpaRepository<PanelAccountOtp, Long> {

    Optional<PanelAccountOtp> findTopByEmailIgnoreCaseAndStatusOrderByCreatedAtDesc(String email, String status);

    List<PanelAccountOtp> findByEmailIgnoreCaseAndStatus(String email, String status);
}
