package com.carland.carland_service.security;

import com.carland.carland_service.entity.PanelHelper;
import com.carland.carland_service.repository.AdminSectionGrantRepository;
import com.carland.carland_service.repository.PanelHelperRepository;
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
    private PanelHelperRepository helpers;

    @Mock
    private AdminSectionGrantRepository grants;

    private AdminAccessService service;

    @BeforeEach
    void setUp() {
        service = new AdminAccessService(helpers, grants);
        ReflectionTestUtils.setField(service, "panelPhone", "+994500000000");
        ReflectionTestUtils.setField(service, "accessTokenSecretKey", SECRET);
        ReflectionTestUtils.setField(service, "panelTokenSeconds", 3600);
        ReflectionTestUtils.setField(service, "issuerKey", "carland");
    }

    @Test
    void ownerStaysOwnerAndHelperNeedsAnActiveRow() {
        String owner = token("+994500000000", "USER");
        MockHttpServletRequest ownerRequest = request(owner);
        assertEquals(AdminAccessService.Status.OK, service.inspect(ownerRequest));
        assertTrue(service.isOwner(ownerRequest));
        assertFalse(service.isHelper(ownerRequest));

        PanelHelper helper = PanelHelper.builder()
                .id(8L)
                .phoneNumber(PanelHelpers.PHONE)
                .name("Helper")
                .role(PanelHelpers.ROLE)
                .status(PanelHelpers.STATUS_ACTIVE)
                .build();
        when(helpers.findByPhoneNumber(PanelHelpers.PHONE)).thenReturn(Optional.of(helper));
        String helperToken = service.issueHelperToken(helper);
        MockHttpServletRequest helperRequest = request(helperToken);
        assertEquals(AdminAccessService.Status.OK, service.inspect(helperRequest));
        assertTrue(service.isHelper(helperRequest));
        assertFalse(service.isOwner(helperRequest));
        assertEquals(com.carland.carland_service.enums.UserRoles.USER, service.auditRole(helperRequest));

        helper.setStatus("BLOCKED");
        assertEquals(AdminAccessService.Status.FORBIDDEN, service.inspect(request(helperToken)));
    }

    private static MockHttpServletRequest request(String token) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie(AdminAccessService.COOKIE, token));
        return request;
    }

    private static String token(String phone, String role) {
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        return Jwts.builder()
                .subject(phone)
                .claim("role", role)
                .issuedAt(new Date())
                .expiration(Date.from(Instant.now().plusSeconds(3600)))
                .signWith(key)
                .compact();
    }
}
