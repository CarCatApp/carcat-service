package com.carland.carland_service.service;

import com.carland.carland_service.dto.booking.AdminBranchOption;
import com.carland.carland_service.dto.booking.AdminPartnerBranches;
import com.carland.carland_service.entity.Branch;
import com.carland.carland_service.entity.Partner;
import com.carland.carland_service.repository.BranchRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * tr: Super admin filial seçici. Partner adına göre grup.
 * en: Super-admin branch picker. Grouped by partner name.
 */
@Service
@RequiredArgsConstructor
public class AdminBranchCatalogService {

    private final BranchRepository branchRepository;

    @Transactional(readOnly = true)
    public List<AdminPartnerBranches> grouped() {
        Map<Long, AdminPartnerBranches> groups = new LinkedHashMap<>();
        for (Branch branch : branchRepository.findAllWithPartnerOrderByName()) {
            Partner partner = branch.getPartner();
            Long partnerId = partner == null || partner.getId() == null ? 0L : partner.getId();
            String partnerName = partner == null || partner.getName() == null || partner.getName().isBlank()
                    ? "—"
                    : partner.getName().trim();
            AdminPartnerBranches group = groups.computeIfAbsent(partnerId, id -> AdminPartnerBranches.builder()
                    .id(id)
                    .name(partnerName)
                    .branches(new ArrayList<>())
                    .build());
            String branchName = branch.getName() == null ? "" : branch.getName().trim();
            group.getBranches().add(AdminBranchOption.builder()
                    .id(branch.getId())
                    .name(branchName)
                    .partnerId(partnerId)
                    .partnerName(partnerName)
                    .label(partnerName + " — " + branchName)
                    .build());
        }
        return List.copyOf(groups.values());
    }
}
