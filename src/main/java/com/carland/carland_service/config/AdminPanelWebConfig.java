package com.carland.carland_service.config;

import com.carland.carland_service.security.AdminPanelGuardInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * tr: /admin isteklerinde yardımcı bölüm kilidini çalıştırır.
 * en: Runs the helper section lock on /admin requests.
 */
@Configuration
@RequiredArgsConstructor
public class AdminPanelWebConfig implements WebMvcConfigurer {

    private final AdminPanelGuardInterceptor adminPanelGuardInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(adminPanelGuardInterceptor).addPathPatterns("/admin/**");
    }
}
