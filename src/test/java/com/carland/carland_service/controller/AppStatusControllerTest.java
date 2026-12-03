package com.carland.carland_service.controller;

import com.carland.carland_service.dto.response.AppStatusResponse;
import com.carland.carland_service.security.CustomFilter;
import com.carland.carland_service.security.JWTConfiguration;
import com.carland.carland_service.service.FeatureFlagService;
import com.carland.carland_service.service.MaintenanceModeService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = AppStatusController.class)
@AutoConfigureMockMvc
@Import({JWTConfiguration.class, CustomFilter.class})
class AppStatusControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    MaintenanceModeService maintenanceModeService;

    @MockitoBean
    FeatureFlagService featureFlagService;

    @Test
    void publicStatusNeedsNoToken() throws Exception {
        when(maintenanceModeService.publicStatus("en")).thenReturn(AppStatusResponse.builder()
                .maintenance(true)
                .title("Technical work in progress")
                .message("The app is briefly unavailable. We'll be back soon.")
                .expectedEndAt("2026-12-03T23:00:00+04:00")
                .build());

        mockMvc.perform(get("/api/v1/public/app-status").header("Accept-Language", "en"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("max-age=10")))
                .andExpect(header().string("Vary", org.hamcrest.Matchers.containsString("Accept-Language")))
                .andExpect(jsonPath("$.maintenance").value(true))
                .andExpect(jsonPath("$.title").value("Technical work in progress"))
                .andExpect(jsonPath("$.expectedEndAt").value("2026-12-03T23:00:00+04:00"));
    }

    @Test
    void shortPathIsAlsoPublic() throws Exception {
        when(maintenanceModeService.publicStatus(null)).thenReturn(AppStatusResponse.builder()
                .maintenance(false)
                .build());

        mockMvc.perform(get("/public/app-status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.maintenance").value(false));
    }
}
