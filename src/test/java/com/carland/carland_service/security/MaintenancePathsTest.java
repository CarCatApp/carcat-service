package com.carland.carland_service.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MaintenancePathsTest {

    @Test
    void blocksMobileApiAndLeavesTheDoorsOpen() {
        assertTrue(MaintenancePaths.blockedWhenOn("/api/v1/cars"));
        assertTrue(MaintenancePaths.blockedWhenOn("/server-carland/api/v1/cars"));

        assertFalse(MaintenancePaths.blockedWhenOn("/api/v1/public/app-status"));
        assertFalse(MaintenancePaths.blockedWhenOn("/public/app-status"));
        assertFalse(MaintenancePaths.blockedWhenOn("/server-carland/public/app-status"));
        assertFalse(MaintenancePaths.blockedWhenOn("/admin/maintenance"));
        assertFalse(MaintenancePaths.blockedWhenOn("/webhook/partner/hyper"));
        assertFalse(MaintenancePaths.blockedWhenOn("/actuator/health"));
    }
}
