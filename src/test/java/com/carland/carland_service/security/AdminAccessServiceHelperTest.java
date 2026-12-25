package com.carland.carland_service.security;

import com.carland.carland_service.entity.PanelAccount;
import com.carland.carland_service.repository.AdminSectionGrantRepository;
import com.carland.carland_service.repository.PanelAccountRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminAccessServiceHelperTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef";

    @Mock
    private PanelAccountRepository accounts;

    @Mock
    private AdminSectionGrantRepository grants;

    private AdminAccessService service;

    @BeforeEach
    void setUp() {
        service = new AdminAccessService(accounts, grants);
        ReflectionTestUtils.setField(service, "accessTokenSecretKey", SECRET);
        ReflectionTestUtils.setField(service, "panelTokenSeconds", 3600);
        ReflectionTestUtils.setField(service, "issuerKey", "carland");
    }

    @Test
    void ownerStaysOwnerAndHelperNeedsAnActiveRow() {
        PanelAccount owner = PanelAccount.builder()
                .id(1L)
                .email("owner@example.com")
                .role(PanelAccounts.ROLE_ADMIN)
                .status(PanelAccounts.STATUS_ACTIVE)
                .name("Owner")
                .build();
        when(accounts.findByEmailIgnoreCase("owner@example.com")).thenReturn(Optional.of(owner));
        String ownerToken = service.issueToken(owner);
        MockHttpServletRequest ownerRequest = request(ownerToken);
        assertEquals(AdminAccessService.Status.OK, service.inspect(ownerRequest));
        assertTrue(service.isOwner(ownerRequest));
        assertFalse(service.isHelper(ownerRequest));
        assertEquals("owner@example.com", service.actor(ownerRequest));

        PanelAccount helper = PanelAccount.builder()
                .id(8L)
                .email("helper@example.com")
                .name("Helper")
                .role(PanelAccounts.ROLE_HELPER)
                .status(PanelAccounts.STATUS_ACTIVE)
                .build();
        when(accounts.findByEmailIgnoreCase("helper@example.com")).thenReturn(Optional.of(helper));
        String helperToken = service.issueToken(helper);
        MockHttpServletRequest helperRequest = request(helperToken);
        assertEquals(AdminAccessService.Status.OK, service.inspect(helperRequest));
        assertTrue(service.isHelper(helperRequest));
        assertFalse(service.isOwner(helperRequest));
        assertEquals("helper@example.com", service.actor(helperRequest));
        assertEquals(com.carland.carland_service.enums.UserRoles.USER, service.auditRole(helperRequest));

        helper.setStatus("BLOCKED");
        assertEquals(AdminAccessService.Status.FORBIDDEN, service.inspect(request(helperToken)));
    }

    @Test
    void oldPhoneTokenIsRejected() {
        String phone = token("+994500000000", "USER");
        assertEquals(AdminAccessService.Status.FORBIDDEN, service.inspect(request(phone)));
    }

    private static MockHttpServletRequest request(String token) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie(AdminAccessService.COOKIE, token));
        return request;
    }

    private static String token(String subject, String role) {
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        return Jwts.builder()
                .subject(subject)
                .claim("role", role)
                .issuedAt(new Date())
                .expiration(Date.from(Instant.now().plusSeconds(3600)))
                .signWith(key)
                .compact();
    }
}
