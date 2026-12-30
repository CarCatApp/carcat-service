package com.carland.carland_service.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JpaOsivConfigTest {

    @Test
    void skipsStaffAndChatLivePaths() {
        assertTrue(JpaOsivConfig.isSseLiveRequest(req("/api/v1/booking/staff/live")));
        assertTrue(JpaOsivConfig.isSseLiveRequest(req("/api/v1/booking/staff/live/head")));
        assertTrue(JpaOsivConfig.isSseLiveRequest(req("/api/v1/booking/staff/live/partner")));
        assertTrue(JpaOsivConfig.isSseLiveRequest(req("/server-carland/api/v1/booking/staff/live")));
        assertTrue(JpaOsivConfig.isSseLiveRequest(req("/api/v1/booking/bookings/x/messages/live")));
        assertTrue(JpaOsivConfig.isSseLiveRequest(req("/api/v1/booking/staff/bookings/9/messages/live")));
    }

    @Test
    void keepsOsivForOrdinaryApis() {
        assertFalse(JpaOsivConfig.isSseLiveRequest(req("/api/v1/booking/staff/bookings")));
        assertFalse(JpaOsivConfig.isSseLiveRequest(req("/api/v1/banners")));
        assertFalse(JpaOsivConfig.isSseLiveRequest(req("/api/v1/car/get/list/by/user")));
    }

    private static MockHttpServletRequest req(String uri) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI(uri);
        return request;
    }
}
