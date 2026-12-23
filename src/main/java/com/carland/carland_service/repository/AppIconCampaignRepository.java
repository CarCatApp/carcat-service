package com.carland.carland_service.repository;

import com.carland.carland_service.entity.AppIconCampaign;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AppIconCampaignRepository extends JpaRepository<AppIconCampaign, Long> {

    List<AppIconCampaign> findByEnabledTrue();

    List<AppIconCampaign> findAllByOrderByStartsAtAscIdAsc();
}
