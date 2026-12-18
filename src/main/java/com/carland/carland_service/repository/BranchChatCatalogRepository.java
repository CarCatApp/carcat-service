package com.carland.carland_service.repository;

import com.carland.carland_service.entity.BranchChatCatalogMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface BranchChatCatalogRepository extends JpaRepository<BranchChatCatalogMessage, Long> {

    List<BranchChatCatalogMessage> findAllByOrderBySortOrderAscIdAsc();
}
