package com.carland.carland_service.repository;

import com.carland.carland_service.entity.PushPayloadTemplate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PushPayloadTemplateRepository extends JpaRepository<PushPayloadTemplate, Long> {

    List<PushPayloadTemplate> findAllByOrderByIdAsc();
}
