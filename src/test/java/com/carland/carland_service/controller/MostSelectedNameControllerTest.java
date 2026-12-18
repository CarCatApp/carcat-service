package com.carland.carland_service.controller;

import com.carland.carland_service.security.AdminAccessService;
import com.carland.carland_service.security.BusinessAccessClaims;
import com.carland.carland_service.security.CustomFilter;
import com.carland.carland_service.security.JWTConfiguration;
import com.carland.carland_service.service.FeatureFlagService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = MostSelectedNameController.class)
@AutoConfigureMockMvc
@Import({JWTConfiguration.class, CustomFilter.class})
class MostSelectedNameControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    BusinessAccessClaims businessAccessClaims;

    @MockitoBean
    FeatureFlagService featureFlagService;

    @MockitoBean
    AdminAccessService adminAccessService;

    @Test
    void nameIsPlainTextWithoutToken() throws Exception {
        mockMvc.perform(get("/api/v1/public/most-selected-name"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", org.hamcrest.Matchers.containsString("text/plain")))
                .andExpect(header().string("Content-Type", org.hamcrest.Matchers.containsString("charset=UTF-8")))
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
                .andExpect(content().string("Most selected"));
    }

    @Test
    void brokenBearerStillReturnsTheName() throws Exception {
        mockMvc.perform(get("/api/v1/public/most-selected-name")
                        .header("Authorization", "Bearer bozuk.token.degeri"))
                .andExpect(status().isOk())
                .andExpect(content().string("Most selected"));
    }
}
