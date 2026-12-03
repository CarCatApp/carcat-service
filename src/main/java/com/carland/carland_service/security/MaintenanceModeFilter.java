package com.carland.carland_service.security;

import com.carland.carland_service.service.MaintenanceModeService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * tr: Bakım açıkken mobil /api çağrıları 503 döner. Durum ucu, admin, webhook ve sağlık geçer.
 * en: While maintenance is on, mobile /api calls return 503. Status, admin, webhooks and health pass.
 */
public class MaintenanceModeFilter extends OncePerRequestFilter {

    private final MaintenanceModeService maintenanceModeService;
    private final ObjectMapper objectMapper;

    public MaintenanceModeFilter(MaintenanceModeService maintenanceModeService, ObjectMapper objectMapper) {
        this.maintenanceModeService = maintenanceModeService;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !MaintenancePaths.blockedWhenOn(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }
        MaintenanceModeService.Gate gate = maintenanceModeService.gate(request.getHeader("Accept-Language"));
        if (!gate.blocking()) {
            filterChain.doFilter(request, response);
            return;
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", "MAINTENANCE_MODE");
        body.put("message", gate.message());
        body.put("expectedEndAt", gate.expectedEndAt());
        response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
        response.setHeader("Retry-After", Long.toString(gate.retryAfterSeconds()));
        response.setHeader("Cache-Control", "no-store");
        response.setContentType("application/json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(objectMapper.writeValueAsString(body));
    }
}
