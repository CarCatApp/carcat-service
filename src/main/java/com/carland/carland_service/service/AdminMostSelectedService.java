package com.carland.carland_service.service;

import com.carland.carland_service.dto.request.AdminMostSelectedRequest;
import com.carland.carland_service.dto.response.AdminMostSelectedBranchRow;
import com.carland.carland_service.dto.response.AdminMostSelectedServiceRow;
import com.carland.carland_service.entity.Branch;
import com.carland.carland_service.entity.BranchIndividualService;
import com.carland.carland_service.entity.IndividualService;
import com.carland.carland_service.entity.Partner;
import com.carland.carland_service.exceptions.MissingFieldException;
import com.carland.carland_service.exceptions.ResourceNotFoundException;
import com.carland.carland_service.repository.BranchIndividualServiceRepository;
import com.carland.carland_service.repository.BranchRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * tr: Filialın öz individual sətirində «Ən çox seçilən». Siyahı Redis-də deyil, növbəti GET bazadan oxuyur.
 * en: "Most selected" on the branch's own individual-service row. The list is not in Redis, so the next GET reads the database.
 */
@Service
@RequiredArgsConstructor
public class AdminMostSelectedService {

    private static final TypeReference<Map<String, String>> MAP = new TypeReference<>() {
    };

    private final BranchRepository branchRepository;
    private final BranchIndividualServiceRepository branchIndividualServiceRepository;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public List<AdminMostSelectedBranchRow> branches() {
        List<Branch> branches = branchRepository.findAllWithPartnerOrderByName();
        List<AdminMostSelectedBranchRow> rows = new ArrayList<>();
        if (branches == null) {
            return rows;
        }
        for (Branch branch : branches) {
            if (branch == null || branch.getId() == null) {
                continue;
            }
            rows.add(new AdminMostSelectedBranchRow(branch.getId(), label(branch)));
        }
        return rows;
    }

    @Transactional(readOnly = true)
    public List<AdminMostSelectedServiceRow> services(Long branchId) {
        requireBranch(branchId);
        List<BranchIndividualService> found = branchIndividualServiceRepository.findByBranch_Id(branchId);
        List<AdminMostSelectedServiceRow> rows = new ArrayList<>();
        if (found == null) {
            return rows;
        }
        List<BranchIndividualService> active = new ArrayList<>();
        for (BranchIndividualService row : found) {
            if (open(row)) {
                active.add(row);
            }
        }
        active.sort(Comparator
                .comparing((BranchIndividualService row) -> sortOf(row.getIndividualService()))
                .thenComparing(row -> row.getIndividualService().getId()));
        for (BranchIndividualService row : active) {
            IndividualService catalog = row.getIndividualService();
            rows.add(new AdminMostSelectedServiceRow(
                    catalog.getId(),
                    catalog.getCode(),
                    nameOf(catalog),
                    Boolean.TRUE.equals(row.getMostSelected())));
        }
        return rows;
    }

    @Transactional
    public AdminMostSelectedServiceRow set(Long branchId, Long serviceId, AdminMostSelectedRequest body) {
        if (body == null || body.getMostSelected() == null) {
            throw MissingFieldException.required("mostSelected");
        }
        requireBranch(branchId);
        BranchIndividualService row = branchIndividualServiceRepository
                .findByBranch_IdAndIndividualService_Id(branchId, serviceId)
                .orElseThrow(() -> new ResourceNotFoundException("service not found"));
        if (!open(row)) {
            throw new ResourceNotFoundException("service not found");
        }
        row.setMostSelected(body.getMostSelected());
        branchIndividualServiceRepository.save(row);
        IndividualService catalog = row.getIndividualService();
        return new AdminMostSelectedServiceRow(
                catalog.getId(),
                catalog.getCode(),
                nameOf(catalog),
                Boolean.TRUE.equals(row.getMostSelected()));
    }

    private void requireBranch(Long branchId) {
        if (branchId == null || branchRepository.findById(branchId).isEmpty()) {
            throw new ResourceNotFoundException("Branch not found");
        }
    }

    private static boolean open(BranchIndividualService row) {
        if (row == null || !Boolean.TRUE.equals(row.getActive())) {
            return false;
        }
        IndividualService catalog = row.getIndividualService();
        return catalog != null && catalog.getId() != null && Boolean.TRUE.equals(catalog.getActive());
    }

    private static int sortOf(IndividualService catalog) {
        return catalog.getSortOrder() == null ? 0 : catalog.getSortOrder();
    }

    private static String label(Branch branch) {
        Partner partner = branch.getPartner();
        String partnerName = partner == null || partner.getName() == null ? "" : partner.getName().trim();
        String branchName = branch.getName() == null ? "" : branch.getName().trim();
        if (partnerName.isEmpty()) {
            return branchName.isEmpty() ? String.valueOf(branch.getId()) : branchName;
        }
        if (branchName.isEmpty()) {
            return partnerName;
        }
        return partnerName + " · " + branchName;
    }

    private String nameOf(IndividualService catalog) {
        String json = catalog.getTitleJson();
        if (json != null && !json.isBlank()) {
            try {
                Map<String, String> titles = objectMapper.readValue(json, MAP);
                String az = titles.get("az");
                if (az != null && !az.isBlank()) {
                    return az.trim();
                }
                String en = titles.get("en");
                if (en != null && !en.isBlank()) {
                    return en.trim();
                }
            } catch (Exception ignored) {
                // kod qalır
            }
        }
        return catalog.getCode() == null ? "" : catalog.getCode();
    }
}
