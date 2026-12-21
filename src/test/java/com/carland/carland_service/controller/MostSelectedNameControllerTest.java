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
    void missingLanguageIsAzerbaijaniPlainText() throws Exception {
        mockMvc.perform(get("/api/v1/public/most-selected-name"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", org.hamcrest.Matchers.containsString("text/plain")))
                .andExpect(header().string("Content-Type", org.hamcrest.Matchers.containsString("charset=UTF-8")))
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
                .andExpect(header().stringValues("Vary", org.hamcrest.Matchers.hasItem("Accept-Language")))
                .andExpect(content().string("Ən çox tövsiyə olunan"));
    }

    @Test
    void acceptLanguagePicksOneOfThree() throws Exception {
        mockMvc.perform(get("/api/v1/public/most-selected-name").header("Accept-Language", "en"))
                .andExpect(status().isOk())
                .andExpect(content().string("Most recommended"));
        mockMvc.perform(get("/api/v1/public/most-selected-name").header("Accept-Language", "ru-RU"))
                .andExpect(status().isOk())
                .andExpect(content().string("Чаще всего рекомендуют"));
        mockMvc.perform(get("/api/v1/public/most-selected-name").header("Accept-Language", "az-AZ,en;q=0.8"))
                .andExpect(status().isOk())
                .andExpect(content().string("Ən çox tövsiyə olunan"));
        mockMvc.perform(get("/api/v1/public/most-selected-name").header("Accept-Language", "tr"))
                .andExpect(status().isOk())
                .andExpect(content().string("Ən çox tövsiyə olunan"));
    }

    @Test
    void brokenBearerStillReturnsTheName() throws Exception {
        mockMvc.perform(get("/api/v1/public/most-selected-name")
                        .header("Authorization", "Bearer bozuk.token.degeri")
                        .header("Accept-Language", "en"))
                .andExpect(status().isOk())
                .andExpect(content().string("Most recommended"));
    }
}
