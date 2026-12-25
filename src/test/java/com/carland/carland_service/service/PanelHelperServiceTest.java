package com.carland.carland_service.service;

import com.carland.carland_service.entity.AdminSectionGrant;
import com.carland.carland_service.repository.AdminSectionGrantRepository;
import com.carland.carland_service.security.AdminAccessService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PanelHelperServiceTest {

    @Mock
    private AdminSectionGrantRepository grants;
    @Mock
    private AdminAccessService adminAccessService;

    private PanelHelperService service;

    @BeforeEach
    void setUp() {
        service = new PanelHelperService(grants, adminAccessService);
    }

    @Test
    void unknownSwitchIsIgnored() {
        when(grants.findById(any())).thenReturn(java.util.Optional.empty());
        service.saveOpen(java.util.List.of("cars", "not-a-section"));
        ArgumentCaptor<AdminSectionGrant> saved = ArgumentCaptor.forClass(AdminSectionGrant.class);
        org.mockito.Mockito.verify(grants, org.mockito.Mockito.atLeastOnce()).save(saved.capture());
        assertTrue(saved.getAllValues().stream().anyMatch(row -> "cars".equals(row.getSectionKey()) && row.isEnabled()));
        assertTrue(saved.getAllValues().stream().noneMatch(row -> "not-a-section".equals(row.getSectionKey())));
        assertTrue(saved.getAllValues().stream().anyMatch(row -> "users".equals(row.getSectionKey()) && !row.isEnabled()));
    }
}
