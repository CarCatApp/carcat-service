package com.carland.carland_service.controller;

import com.carland.carland_service.dto.request.AdminBannerSaveRequest;
import com.carland.carland_service.dto.response.BannerPercentMode;
import com.carland.carland_service.security.AdminAccessService;
import com.carland.carland_service.security.BusinessAccessClaims;
import com.carland.carland_service.service.AdminBannerService;
import com.carland.carland_service.service.FeatureFlagService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = AdminBannerController.class)
@AutoConfigureMockMvc(addFilters = false)
class AdminBannerControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminAccessService adminAccessService;

    @MockitoBean
    private AdminBannerService adminBannerService;

    @MockitoBean
    private FeatureFlagService featureFlagService;

    @MockitoBean
    private BusinessAccessClaims businessAccessClaims;

    @Test
    void guestIsSentToLogin() throws Exception {
        when(adminAccessService.isPanelAdmin(any())).thenReturn(false);

        mockMvc.perform(get("/admin/banners").accept("text/html"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("https://digital-innovation.agency/admin/"));
    }

    @Test
    void panelAdminGetsThePage() throws Exception {
        when(adminAccessService.isPanelAdmin(any())).thenReturn(true);

        mockMvc.perform(get("/admin/banners").accept("text/html"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(">banner<")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"createBtn\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(">branchId<")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(">showing<")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(">status<")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("value=\"promo\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"context\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"titleEn\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"titleRu\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"descriptionEn\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"expireDate\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"percent\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"editPercent\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(">%</label>")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"percentKnob\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(">hamısı<")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(">faizsiz<")));
    }

    @Test
    void percentModeGetAndPutReachTheService() throws Exception {
        when(adminAccessService.isPanelAdmin(any())).thenReturn(true);
        when(adminBannerService.percentMode()).thenReturn(BannerPercentMode.builder().mode("all").build());
        when(adminBannerService.savePercentMode("with")).thenReturn(BannerPercentMode.builder().mode("with").build());

        mockMvc.perform(get("/admin/banners/percent-mode"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"mode\":\"all\"}"));

        mockMvc.perform(put("/admin/banners/percent-mode")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mode\":\"with\"}"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"mode\":\"with\"}"));

        verify(adminBannerService).savePercentMode("with");
    }

    @Test
    void percentModeRequiresPanelToken() throws Exception {
        when(adminAccessService.isPanelAdmin(any())).thenReturn(false);

        mockMvc.perform(get("/admin/banners/percent-mode"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/admin/banners/percent-mode")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mode\":\"with\"}"))
                .andExpect(status().isUnauthorized());

        verify(adminBannerService, never()).percentMode();
        verify(adminBannerService, never()).savePercentMode(any());
    }

    @Test
    void createRequiresPanelToken() throws Exception {
        when(adminAccessService.isPanelAdmin(any())).thenReturn(false);

        mockMvc.perform(post("/admin/banners")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"A\",\"description\":\"abc\",\"branchId\":1}"))
                .andExpect(status().isUnauthorized());

        verify(adminBannerService, never()).create(any());
    }

    @Test
    void showingPutReachesTheEdit() throws Exception {
        when(adminAccessService.isPanelAdmin(any())).thenReturn(true);

        mockMvc.perform(put("/admin/banners/5")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"showing\":true}"))
                .andExpect(status().isOk());

        verify(adminBannerService).update(eq(5L), any());
    }

    @Test
    void jsonPercentFieldReachesTheEdit() throws Exception {
        when(adminAccessService.isPanelAdmin(any())).thenReturn(true);

        mockMvc.perform(put("/admin/banners/5")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"A\",\"description\":\"abc\",\"%\":\"20\"}"))
                .andExpect(status().isOk());

        ArgumentCaptor<AdminBannerSaveRequest> body = ArgumentCaptor.forClass(AdminBannerSaveRequest.class);
        verify(adminBannerService).update(eq(5L), body.capture());
        assertEquals("20", body.getValue().getPercent());
    }
}
