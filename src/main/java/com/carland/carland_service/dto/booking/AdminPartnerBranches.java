package com.carland.carland_service.dto.booking;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminPartnerBranches {
    Long id;
    String name;
    @Builder.Default
    List<AdminBranchOption> branches = new ArrayList<>();
}
