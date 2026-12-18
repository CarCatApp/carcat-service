package com.carland.carland_service.service;

import com.carland.carland_service.dto.booking.AdminBranchOption;
import com.carland.carland_service.dto.booking.AdminPartnerBranches;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AdminOpsFiltersTest {

    @Test
    void confirmedIncludesInstantAndRejectedIncludesCancel() {
        assertTrue(AdminOpsFilters.statuses("confirmed").contains("auto_accepted"));
        assertTrue(AdminOpsFilters.statuses("confirmed").contains("confirmed"));
        assertTrue(AdminOpsFilters.statuses("rejected").containsAll(List.of("rejected", "canceled", "cancelled", "no_show")));
        assertEquals(List.of("pending"), AdminOpsFilters.statuses("pending"));
        assertEquals("pending", AdminOpsFilters.statusKey(null));
        assertEquals("all", AdminOpsFilters.statusKey("all"));
        assertTrue(AdminOpsFilters.hiddenList("hidden"));
        assertFalse(AdminOpsFilters.hiddenList("all"));
    }

    @Test
    void emptyBranchListMeansEveryBranchInSql() {
        assertEquals(1, AdminOpsFilters.sqlAll(List.of()));
        assertEquals(List.of(-1L), AdminOpsFilters.sqlIds(List.of()));
        assertEquals(0, AdminOpsFilters.sqlAll(List.of(28L, 4L)));
        assertEquals(List.of(28L, 4L), AdminOpsFilters.ids(Arrays.asList(28L, null, 28L, 4L)));
    }

    @Test
    void partnerOnlyUrlChecksThatPartnersBranches() {
        AdminPartnerBranches hyper = AdminPartnerBranches.builder()
                .id(1L)
                .name("Hyper")
                .branches(List.of(branch(28L, "28"), branch(29L, "Babek")))
                .build();
        AdminPartnerBranches kia = AdminPartnerBranches.builder()
                .id(2L)
                .name("Kia")
                .branches(List.of(branch(7L, "Babek")))
                .build();
        List<AdminPartnerBranches> partners = List.of(hyper, kia);
        assertEquals(List.of(28L, 29L), AdminOpsFilters.checkedBranchIds(partners, List.of(), List.of(1L)));
        assertEquals(List.of(28L, 7L), AdminOpsFilters.checkedBranchIds(partners, List.of(28L, 7L), List.of()));
        assertEquals("28", AdminOpsFilters.selectedLabel(partners, List.of(28L)));
        assertEquals("2 filial", AdminOpsFilters.selectedLabel(partners, List.of(28L, 7L)));
        assertEquals("Bütün filiallar", AdminOpsFilters.selectedLabel(partners, List.of()));
    }

    private static AdminBranchOption branch(long id, String name) {
        return AdminBranchOption.builder().id(id).name(name).build();
    }
}
