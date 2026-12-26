package com.carland.carland_service.controller;

import com.carland.carland_service.dto.response.AppIconCampaignAdminResponse;
import com.carland.carland_service.security.AdminAccessService;
import com.carland.carland_service.security.BusinessAccessClaims;
import com.carland.carland_service.service.AppIconCampaignService;
import com.carland.carland_service.service.FeatureFlagService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {AdminAppIconController.class, AdminAppIconRestController.class})
@AutoConfigureMockMvc(addFilters = false)
class AdminAppIconControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    AdminAccessService adminAccessService;

    @MockitoBean
    AppIconCampaignService appIconCampaignService;

    @MockitoBean
    FeatureFlagService featureFlagService;

    @MockitoBean
    com.carland.carland_service.service.PanelAuditService panelAuditService;

    @MockitoBean
    BusinessAccessClaims businessAccessClaims;

    @Test
    void guestIsSentToLogin() throws Exception {
        when(adminAccessService.isPanelAdmin(any())).thenReturn(false);

        mockMvc.perform(get("/admin/app-icons").accept("text/html"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("https://digital-innovation.agency/admin/"));
    }

    @Test
    void panelPageHasKeysAndTwentyFourHourClock() throws Exception {
        when(adminAccessService.isPanelAdmin(any())).thenReturn(true);

        mockMvc.perform(get("/admin/app-icons").accept("text/html"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("NOVRUZ")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("NEW_YEAR")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"startHour\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"endMinute\"")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("type=\"time\""))));
    }

    @Test
    void jsonRequiresThePanelPhone() throws Exception {
        when(adminAccessService.inspect(any())).thenReturn(AdminAccessService.Status.MISSING);

        mockMvc.perform(get("/admin/app-icons").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
        verify(appIconCampaignService, never()).list();
    }

    @Test
    void createAndDisableStayOnAdminApi() throws Exception {
        when(adminAccessService.inspect(any())).thenReturn(AdminAccessService.Status.OK);
        when(adminAccessService.actor(any())).thenReturn("994501112233");
        when(appIconCampaignService.list()).thenReturn(List.of());
        when(appIconCampaignService.create(any(), org.mockito.ArgumentMatchers.eq("994501112233")))
                .thenReturn(AppIconCampaignAdminResponse.builder()
                        .id(1L)
                        .iconKey("NOVRUZ")
                        .enabled(true)
                        .startsAt("2027-03-20T00:00:00+04:00")
                        .endsAt("2027-03-27T00:00:00+04:00")
                        .startDate("2027-03-20")
                        .startTime("00:00")
                        .endDate("2027-03-27")
                        .endTime("00:00")
                        .build());
        when(appIconCampaignService.update(org.mockito.ArgumentMatchers.eq(1L), any(),
                org.mockito.ArgumentMatchers.eq("994501112233")))
                .thenReturn(AppIconCampaignAdminResponse.builder()
                        .id(1L)
                        .iconKey("NOVRUZ")
                        .enabled(false)
                        .build());

        mockMvc.perform(get("/admin/app-icons").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk());
        mockMvc.perform(post("/admin/app-icons")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"iconKey\":\"NOVRUZ\",\"enabled\":true,\"startDate\":\"2027-03-20\",\"startTime\":\"00:00\",\"endDate\":\"2027-03-27\",\"endTime\":\"00:00\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.iconKey").value("NOVRUZ"));
        mockMvc.perform(put("/admin/app-icons/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"iconKey\":\"NOVRUZ\",\"enabled\":false,\"startDate\":\"2027-03-20\",\"startTime\":\"00:00\",\"endDate\":\"2027-03-27\",\"endTime\":\"00:00\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));
    }
}
