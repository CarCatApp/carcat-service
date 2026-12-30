package com.carland.carland_service.config;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.orm.jpa.support.OpenEntityManagerInViewFilter;

/**
 * tr: OSIV çoğu HTTP için açık kalır; SSE live hatlarında kapalıdır.
 *     SseEmitter(0) request bitmez — OSIV JDBC'yi saatlerce tutardı (active platosu / false leak).
 *     Auth kısa @Transactional ile yapılır; stream boyunca connection tutulmaz.
 * en: OSIV stays on for most HTTP; off for SSE live paths.
 *     SseEmitter(0) never ends the request — OSIV would hold JDBC for hours (active plateau / false leak).
 *     Auth uses a short @Transactional; the stream does not keep a connection.
 */
@Configuration
public class JpaOsivConfig {

    static boolean isSseLiveRequest(HttpServletRequest request) {
        String uri = request.getRequestURI();
        if (uri == null || uri.isEmpty()) {
            return false;
        }
        return uri.endsWith("/live")
                || uri.endsWith("/live/head")
                || uri.endsWith("/live/partner")
                || uri.contains("/messages/live");
    }

    @Bean
    FilterRegistrationBean<OpenEntityManagerInViewFilter> openEntityManagerInViewFilter() {
        OpenEntityManagerInViewFilter filter = new OpenEntityManagerInViewFilter() {
            @Override
            protected boolean shouldNotFilter(HttpServletRequest request) {
                return isSseLiveRequest(request);
            }
        };
        FilterRegistrationBean<OpenEntityManagerInViewFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setName("openEntityManagerInViewFilter");
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 20);
        registration.addUrlPatterns("/*");
        return registration;
    }
}
