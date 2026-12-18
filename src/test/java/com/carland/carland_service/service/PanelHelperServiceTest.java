package com.carland.carland_service.service;

import com.carland.carland_service.entity.AdminSectionGrant;
import com.carland.carland_service.entity.PanelHelper;
import com.carland.carland_service.repository.AdminSectionGrantRepository;
import com.carland.carland_service.repository.PanelHelperRepository;
import com.carland.carland_service.security.AdminAccessService;
import com.carland.carland_service.security.PanelHelpers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PanelHelperServiceTest {

    private final Argon2PasswordEncoder pins = Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();

    @Mock
    private PanelHelperRepository helpers;
    @Mock
    private AdminSectionGrantRepository grants;
    @Mock
    private AdminAccessService adminAccessService;

    private PanelHelperService service;

    @BeforeEach
    void setUp() {
        service = new PanelHelperService(helpers, grants, adminAccessService);
    }

    @Test
    void loginUsesHelperPinAndDoesNotWriteTheCustomer() {
        PanelHelper row = PanelHelper.builder()
                .id(4L)
                .phoneNumber(PanelHelpers.PHONE)
                .role(PanelHelpers.ROLE)
                .status(PanelHelpers.STATUS_ACTIVE)
                .pinHash(pins.encode("1234"))
                .build();
        when(helpers.findByPhoneNumber(PanelHelpers.PHONE)).thenReturn(Optional.of(row));
        when(adminAccessService.issueHelperToken(row)).thenReturn("jwt");

        assertEquals("jwt", service.loginToken("+994 70 215 15 06", "1234"));
        assertNull(service.loginToken(PanelHelpers.PHONE, "9999"));
        assertNull(service.loginToken("+994500000000", "1234"));
        verify(helpers, never()).save(any());
    }

    @Test
    void initialAccountIsHelperUserAndActive() {
        when(helpers.findByPhoneNumber(PanelHelpers.PHONE)).thenReturn(Optional.empty());

        String pin = service.issueInitialPin();
        ArgumentCaptor<PanelHelper> saved = ArgumentCaptor.forClass(PanelHelper.class);
        verify(helpers).save(saved.capture());

        PanelHelper row = saved.getValue();
        assertEquals(PanelHelpers.PHONE, row.getPhoneNumber());
        assertEquals(PanelHelpers.ROLE, row.getRole());
        assertEquals(PanelHelpers.STATUS_ACTIVE, row.getStatus());
        assertNotEquals(pin, row.getPinHash());
        assertTrue(pins.matches(pin, row.getPinHash()));
        when(helpers.findByPhoneNumber(PanelHelpers.PHONE)).thenReturn(Optional.of(row));
        assertNull(service.issueInitialPin());
    }

    @Test
    void unknownSwitchIsIgnored() {
        when(grants.findById(any())).thenReturn(Optional.empty());
        service.saveOpen(java.util.List.of("cars", "not-a-section"));
        ArgumentCaptor<AdminSectionGrant> saved = ArgumentCaptor.forClass(AdminSectionGrant.class);
        verify(grants, org.mockito.Mockito.atLeastOnce()).save(saved.capture());
        assertTrue(saved.getAllValues().stream().anyMatch(row -> "cars".equals(row.getSectionKey()) && row.isEnabled()));
        assertTrue(saved.getAllValues().stream().noneMatch(row -> "not-a-section".equals(row.getSectionKey())));
        assertTrue(saved.getAllValues().stream().anyMatch(row -> "users".equals(row.getSectionKey()) && !row.isEnabled()));
    }
}
