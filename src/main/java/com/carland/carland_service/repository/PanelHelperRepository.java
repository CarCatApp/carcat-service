package com.carland.carland_service.repository;

import com.carland.carland_service.entity.PanelHelper;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PanelHelperRepository extends JpaRepository<PanelHelper, Long> {

    Optional<PanelHelper> findByPhoneNumber(String phoneNumber);
}
