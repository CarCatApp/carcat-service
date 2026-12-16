package com.carland.carland_service.service;

import com.carland.carland_service.dto.request.AdminMostSelectedRequest;
import com.carland.carland_service.dto.response.AdminMostSelectedServiceRow;
import com.carland.carland_service.entity.Branch;
import com.carland.carland_service.entity.BranchIndividualService;
import com.carland.carland_service.entity.IndividualService;
import com.carland.carland_service.entity.Partner;
import com.carland.carland_service.exceptions.ResourceNotFoundException;
import com.carland.carland_service.repository.BranchIndividualServiceRepository;
import com.carland.carland_service.repository.BranchRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminMostSelectedServiceTest {

    @Mock BranchRepository branches;
    @Mock BranchIndividualServiceRepository rows;

    private AdminMostSelectedService service;

    @BeforeEach
    void setUp() {
        service = new AdminMostSelectedService(branches, rows, new ObjectMapper());
    }

    @Test
    void branchLabelJoinsPartnerAndBranch() {
        Partner partner = Partner.builder().id(1L).name("Hyper").build();
        Branch branch = Branch.builder().id(12L).name("Babək").partner(partner).build();
        when(branches.findAllWithPartnerOrderByName()).thenReturn(List.of(branch));

        assertEquals("Hyper · Babək", service.branches().get(0).getLabel());
        assertEquals(12L, service.branches().get(0).getId());
    }

    @Test
    void servicesAreTheBranchActiveLines() {
        when(branches.findById(12L)).thenReturn(Optional.of(Branch.builder().id(12L).build()));
        IndividualService oil = IndividualService.builder()
                .id(3L).code("MYF").titleJson("{\"az\":\"Yağ\"}").sortOrder(1).active(true).build();
        IndividualService closed = IndividualService.builder()
                .id(8L).code("SLF").titleJson("{\"az\":\"Salon\"}").sortOrder(2).active(true).build();
        when(rows.findByBranch_Id(12L)).thenReturn(List.of(
                BranchIndividualService.builder().individualService(closed).active(false).build(),
                BranchIndividualService.builder().individualService(oil).active(true).mostSelected(null).build()
        ));

        List<AdminMostSelectedServiceRow> list = service.services(12L);

        assertEquals(1, list.size());
        assertEquals(3L, list.get(0).getId());
        assertEquals("Yağ", list.get(0).getName());
        assertFalse(list.get(0).isMostSelected());
    }

    @Test
    void putWritesOnlyThatBranchRow() {
        when(branches.findById(12L)).thenReturn(Optional.of(Branch.builder().id(12L).build()));
        IndividualService oil = IndividualService.builder()
                .id(3L).code("MYF").titleJson("{\"az\":\"Yağ\"}").sortOrder(1).active(true).build();
        BranchIndividualService row = BranchIndividualService.builder()
                .individualService(oil).active(true).mostSelected(false).build();
        when(rows.findByBranch_IdAndIndividualService_Id(12L, 3L)).thenReturn(Optional.of(row));
        when(rows.save(row)).thenReturn(row);
        AdminMostSelectedRequest body = new AdminMostSelectedRequest();
        body.setMostSelected(true);

        AdminMostSelectedServiceRow saved = service.set(12L, 3L, body);

        assertTrue(row.getMostSelected());
        assertTrue(saved.isMostSelected());
    }

    @Test
    void inactiveServiceIsNotSwitched() {
        when(branches.findById(12L)).thenReturn(Optional.of(Branch.builder().id(12L).build()));
        IndividualService oil = IndividualService.builder().id(3L).active(true).code("MYF").build();
        BranchIndividualService row = BranchIndividualService.builder()
                .individualService(oil).active(false).build();
        when(rows.findByBranch_IdAndIndividualService_Id(12L, 3L)).thenReturn(Optional.of(row));
        AdminMostSelectedRequest body = new AdminMostSelectedRequest();
        body.setMostSelected(true);

        assertThrows(ResourceNotFoundException.class, () -> service.set(12L, 3L, body));
        verify(rows, never()).save(row);
    }
}
