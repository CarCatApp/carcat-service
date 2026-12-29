package com.carland.carland_service.security;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AdminSectionGateTest {

    @Test
    void longerPrefixWinsAndUsersKeepTheirDrillDown() {
        assertEquals(AdminSection.IDDA_BALANCE, AdminSection.match("/admin/idda-balance/export"));
        assertEquals(AdminSection.IDDA, AdminSection.match("/admin/idda/export"));
        assertEquals(AdminSection.USERS, AdminSection.match("/admin/users/12/client-events"));
        assertEquals(AdminSection.CLIENT_EVENTS, AdminSection.match("/admin/client-events/issues/4"));
        assertEquals(AdminSection.AUDIT, AdminSection.match("/admin/audit"));
        assertEquals(AdminSection.FEATURE_FLAGS, AdminSection.match("/admin/feature-flags/history"));
        assertEquals(AdminSection.FEATURE_FLAGS, AdminSection.match("/admin/endpoints/3"));
        assertEquals(AdminSection.CARS, AdminSection.match("/admin/partners/9/photo"));
        assertEquals(AdminSection.OPS_BOOKINGS, AdminSection.match("/admin/ops/bookings/data"));
        assertEquals(AdminSection.OPS_CHAT, AdminSection.match("/admin/ops/chat"));
        assertEquals(AdminSection.OPS_ARRIVALS, AdminSection.match("/admin/ops/arrivals"));
        assertEquals(AdminSection.OPS_SLOTS, AdminSection.match("/admin/ops/slots/data"));
        assertEquals(AdminSection.PERMISSIONS, AdminSection.match("/admin/permissions"));
        assertEquals(AdminSection.APP_ICONS, AdminSection.match("/admin/app-icons"));
        assertEquals(AdminSection.CASCO, AdminSection.match("/admin/casco-requests"));
        assertNull(AdminSection.match("/admin/unknown"));
    }

    @Test
    void helperSeesOnlyOpenSections() {
        Set<String> open = Set.of("cars");
        assertTrue(AdminSectionGate.allowed(true, false, "/admin/cars/export", open));
        assertFalse(AdminSectionGate.allowed(true, false, "/admin/users", open));
        assertFalse(AdminSectionGate.allowed(true, false, "/admin/idda-balance", Set.of("idda")));
        assertFalse(AdminSectionGate.allowed(true, false, "/admin/permissions", open));
        assertFalse(AdminSectionGate.allowed(true, false, "/admin/unknown", open));
        assertTrue(AdminSectionGate.allowed(true, false, "/admin/closed", open));
        assertTrue(AdminSectionGate.allowed(true, false, "/admin/login", open));
        assertTrue(AdminSectionGate.allowed(true, false, "/admin/forgot", open));
        assertTrue(AdminSectionGate.allowed(true, false, "/admin/forgot/verify", open));
        assertTrue(AdminSectionGate.allowed(true, false, "/admin/password", open));
        assertTrue(AdminSectionGate.allowed(true, false, "/admin/admin.css", Set.of()));
        assertTrue(AdminSectionGate.allowed(true, true, "/admin/users", Set.of()));
        assertTrue(AdminSectionGate.allowed(false, false, "/admin/users", Set.of()));
        assertEquals("/admin/cars", AdminSectionGate.landing(open));
        assertEquals("/admin/closed", AdminSectionGate.landing(Set.of()));
    }

    @Test
    void newSectionIsClosedUntilGranted() {
        assertFalse(AdminSection.switchable().contains(AdminSection.PERMISSIONS));
        assertFalse(AdminSection.rows(Set.of()).stream().anyMatch(AdminSection.SwitchRow::isOpen));
        assertTrue(AdminSection.rows(Set.of("push")).stream()
                .filter(row -> "push".equals(row.getKey()))
                .allMatch(AdminSection.SwitchRow::isOpen));
    }
}
