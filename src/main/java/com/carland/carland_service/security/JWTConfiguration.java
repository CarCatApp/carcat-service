package com.carland.carland_service.security;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import com.carland.carland_service.digitalhistory.DigitalHistoryPaths;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * tr: Spring Security yapılandırmasıdır; CSRF/form-login'i kapatır, public path'lere (Swagger, legal,
 *     webhook, admin UI vb.) izin verir, kalan tüm istekleri authenticated yapar ve CustomFilter'ı zincire ekler.
 * en: Spring Security configuration; disables CSRF/form-login, permits public paths (Swagger, legal,
 *     webhook, admin UI etc.), requires authentication for everything else and registers CustomFilter in the chain.
 */
@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class JWTConfiguration {

    private final CustomFilter customFilter;

    /**
     * tr: SecurityFilterChain bean'ini kurar: public path izinleri, session politikası ve CustomFilter kaydı burada.
     * en: Builds the SecurityFilterChain bean: public path permissions, session policy and CustomFilter registration.
     */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {

        http
                .cors(Customizer.withDefaults())
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                "/swagger-ui/**",
                                "/swagger-ui.html",
                                "/v3/api-docs/**",
                                "/swagger-resources/**",
                                "/webjars/**",
                                "/swagger-custom.js",
                                "/swagger-auth-config").permitAll()
                        .requestMatchers("/legal/**").permitAll()
                        .requestMatchers("/api/v1/user/customer-cars").permitAll()
                        .requestMatchers("/api/v1/group/by/get/brand/list/with/models").permitAll()
                        .requestMatchers("/webhook/**").permitAll()
                        .requestMatchers("/admin", "/admin/**", "/admin/").permitAll()
                        .requestMatchers("/partner", "/partner/**").permitAll()
                        .requestMatchers("/api/v1/internal/booking/**").permitAll()
                        .requestMatchers("/api/v1/internal/promo/**").permitAll()
                        .requestMatchers("/api/v1/car/test/**").permitAll()
                        .requestMatchers("/api/v1/app-announcements/active").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/banners", "/api/v1/banners/*").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/feature-flags/public/promo").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/public/app-status", "/public/app-status").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/public/most-selected-name").permitAll()
                        .requestMatchers("/api/v1/client-events").permitAll()
                        .requestMatchers("/api/v1/device-tokens/guest").permitAll()
                        .requestMatchers("/api/v1/internal/client-events/**").permitAll()
                        .requestMatchers(HttpMethod.GET, DigitalHistoryPaths.PDF).permitAll()
                        .requestMatchers(HttpMethod.GET, "/verify", "/verify/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/car/digital-history/verify/**").permitAll()
                        .anyRequest().authenticated())

                .addFilterBefore(customFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
