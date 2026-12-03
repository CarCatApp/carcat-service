package com.carland.carland_service.config;

import com.carland.carland_service.security.MaintenanceModeFilter;
import com.carland.carland_service.service.MaintenanceModeService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

/**
 * tr: Bakım filtresi güvenlik zincirinden önce çalışır. Kapalıyken istek olduğu gibi geçer.
 * en: The maintenance filter runs before the security chain. When off, the request continues unchanged.
 */
@Configuration
public class MaintenanceModeFilterConfig {

    @Bean
    MaintenanceModeFilter maintenanceModeFilter(MaintenanceModeService maintenanceModeService, ObjectMapper objectMapper) {
        return new MaintenanceModeFilter(maintenanceModeService, objectMapper);
    }

    @Bean
    FilterRegistrationBean<MaintenanceModeFilter> maintenanceModeFilterRegistration(MaintenanceModeFilter filter) {
        FilterRegistrationBean<MaintenanceModeFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 10);
        registration.addUrlPatterns("/*");
        return registration;
    }
}
