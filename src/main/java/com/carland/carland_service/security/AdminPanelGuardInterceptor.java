package com.carland.carland_service.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.ModelAndView;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

/**
 * tr: Yardımcıda kapalı başlığı menü, doğrudan URL ve API birlikte keser. Süper admin serbest.
 * en: For a helper, a closed section is cut from the menu, the direct URL, and the API together. The super admin is free.
 */
@Component
@RequiredArgsConstructor
public class AdminPanelGuardInterceptor implements HandlerInterceptor {

    public static final String ORIGIN = "https://digital-innovation.agency";

    private final AdminAccessService adminAccessService;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        String path = path(request);
        if (AdminSectionGate.isOpenPath(path) || !adminAccessService.isHelper(request)) {
            return true;
        }
        Set<String> open = adminAccessService.openSectionKeys();
        if (AdminSectionGate.allowed(true, false, path, open)) {
            return true;
        }
        deny(request, response, adminAccessService.landingPath());
        return false;
    }

    @Override
    public void postHandle(HttpServletRequest request, HttpServletResponse response, Object handler, ModelAndView modelAndView) {
        if (modelAndView == null || modelAndView.getViewName() == null || modelAndView.getViewName().startsWith("redirect:")) {
            return;
        }
        boolean owner = adminAccessService.isOwner(request);
        modelAndView.addObject("adminNavBound", Boolean.TRUE);
        modelAndView.addObject("adminOwner", owner);
        if (owner) {
            modelAndView.addObject("adminNavItems", AdminSection.switchable());
            return;
        }
        if (!adminAccessService.isHelper(request)) {
            modelAndView.addObject("adminNavItems", List.of());
            return;
        }
        Set<String> open = adminAccessService.openSectionKeys();
        modelAndView.addObject("adminNavItems", AdminSection.switchable().stream()
                .filter(section -> open.contains(section.getKey()))
                .toList());
    }

    private void deny(HttpServletRequest request, HttpServletResponse response, String landing) throws Exception {
        String accept = request.getHeader("Accept");
        if (accept != null && accept.contains("text/html")) {
            response.sendRedirect(ORIGIN + landing);
            return;
        }
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType("application/json");
        response.getWriter().write("{\"error\":\"forbidden\"}");
    }

    static String path(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String context = request.getContextPath();
        if (context != null && !context.isEmpty() && uri != null && uri.startsWith(context)) {
            uri = uri.substring(context.length());
        }
        return AdminSection.normalize(uri);
    }
}
