package com.carland.carland_service.controller;

import com.carland.carland_service.dto.response.MaintenanceAdminResponse;
import com.carland.carland_service.enums.UserRoles;
import com.carland.carland_service.security.AdminAccessService;
import com.carland.carland_service.service.FeatureFlagService;
import com.carland.carland_service.service.MaintenanceModeService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {AdminMaintenanceController.class, AdminMaintenanceRestController.class})
@AutoConfigureMockMvc(addFilters = false)
class AdminMaintenanceControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    AdminAccessService adminAccessService;

    @MockitoBean
    MaintenanceModeService maintenanceModeService;

    @MockitoBean
    FeatureFlagService featureFlagService;

    @MockitoBean
    com.carland.carland_service.service.PanelAuditService panelAuditService;

    @Test
    void guestIsSentToLogin() throws Exception {
        when(adminAccessService.isPanelAdmin(any())).thenReturn(false);

        mockMvc.perform(get("/admin/maintenance").accept("text/html"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("https://digital-innovation.agency/admin/"));
    }

    @Test
    void panelPageHasSwitchTitleAndClock() throws Exception {
        when(adminAccessService.isPanelAdmin(any())).thenReturn(true);

        mockMvc.perform(get("/admin/maintenance").accept("text/html"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Başlık ve süre")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"enabled\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"titleAz\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"endHour\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"endMinute\"")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("type=\"time\""))));
    }

    @Test
    void jsonRequiresThePanelPhone() throws Exception {
        when(adminAccessService.inspect(any())).thenReturn(AdminAccessService.Status.MISSING);

        mockMvc.perform(get("/admin/maintenance").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
        verify(maintenanceModeService, never()).admin();
    }

    @Test
    void putSavesAndBadHourIs400() throws Exception {
        when(adminAccessService.inspect(any())).thenReturn(AdminAccessService.Status.OK);
        when(adminAccessService.actor(any())).thenReturn("994501112233");
        when(adminAccessService.auditRole(any())).thenReturn(UserRoles.BOSS);
        when(maintenanceModeService.update(any(), org.mockito.ArgumentMatchers.eq("994501112233"), org.mockito.ArgumentMatchers.eq(UserRoles.BOSS)))
                .thenReturn(MaintenanceAdminResponse.builder()
                        .enabled(true)
                        .titleAz("Texniki işlər aparılır")
                        .titleEn("Technical work in progress")
                        .messageAz("mesaj")
                        .messageEn("message")
                        .expectedEndAt("2026-12-03T23:00:00+04:00")
                        .endDate("2026-12-03")
                        .endTime("23:00")
                        .build());

        mockMvc.perform(put("/admin/maintenance")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true,\"endDate\":\"2026-12-03\",\"endTime\":\"23:00\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.endTime").value("23:00"));

        when(maintenanceModeService.update(any(), any(), any()))
                .thenThrow(new IllegalArgumentException("Bitiş saati 24 saat olmalı (00:00–23:59)"));
        mockMvc.perform(put("/admin/maintenance")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true,\"endTime\":\"25:00\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Bitiş saati 24 saat olmalı (00:00–23:59)"));
    }
}
