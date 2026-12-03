package com.carland.carland_service.security;

import com.carland.carland_service.service.MaintenanceModeService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MaintenanceModeFilterTest {

    MaintenanceModeService service;
    MaintenanceModeFilter filter;

    @BeforeEach
    void setUp() {
        service = mock(MaintenanceModeService.class);
        filter = new MaintenanceModeFilter(service, new ObjectMapper());
    }

    @Test
    void mobileCallGets503WhileOn() throws Exception {
        when(service.gate("en")).thenReturn(new MaintenanceModeService.Gate(
                true, "Technical work in progress", "2026-12-03T23:00:00+04:00", 90));
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/cars");
        request.addHeader("Accept-Language", "en");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean passed = new AtomicBoolean();

        filter.doFilter(request, response, (req, res) -> passed.set(true));

        assertFalse(passed.get());
        assertEquals(503, response.getStatus());
        assertEquals("90", response.getHeader("Retry-After"));
        assertTrue(response.getContentAsString().contains("\"code\":\"MAINTENANCE_MODE\""));
        assertTrue(response.getContentAsString().contains("Technical work in progress"));
    }

    @Test
    void missingEndUses300AndNull() throws Exception {
        when(service.gate(null)).thenReturn(new MaintenanceModeService.Gate(true, "Mesaj", null, 300));
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/cars");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> {
            throw new AssertionError("blocked");
        });

        assertEquals(503, response.getStatus());
        assertEquals("300", response.getHeader("Retry-After"));
        assertTrue(response.getContentAsString().contains("\"expectedEndAt\":null"));
    }

    @Test
    void statusAdminAndWebhookStayOpen() throws Exception {
        when(service.gate(org.mockito.ArgumentMatchers.nullable(String.class)))
                .thenReturn(new MaintenanceModeService.Gate(false, null, null, 0));
        assertPasses("/api/v1/public/app-status");
        assertPasses("/public/app-status");
        assertPasses("/admin/maintenance");
        assertPasses("/webhook/partner/hyper");
        assertPasses("/actuator/health");
        verify(service, never()).gate(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void offLetsTheApiThrough() throws Exception {
        when(service.gate(null)).thenReturn(new MaintenanceModeService.Gate(false, null, null, 0));
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/cars");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean passed = new AtomicBoolean();

        filter.doFilter(request, response, (req, res) -> passed.set(true));

        assertTrue(passed.get());
        assertEquals(200, response.getStatus());
    }

    private void assertPasses(String path) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean passed = new AtomicBoolean();
        filter.doFilter(request, response, (req, res) -> passed.set(true));
        assertTrue(passed.get(), path);
    }
}
