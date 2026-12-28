package com.shadiwaley.server.security;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@RequiredArgsConstructor
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final RestAuthenticationEntryPoint restAuthenticationEntryPoint;
    private final RestAccessDeniedHandler restAccessDeniedHandler;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                .csrf(csrf -> csrf.disable())
                .cors(cors -> {})
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                )
                .exceptionHandling(exception -> exception
                        .authenticationEntryPoint(restAuthenticationEntryPoint)
                        .accessDeniedHandler(restAccessDeniedHandler)
                )
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/otp/initiate").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/otp/verify").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/otp/resend/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/refresh").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/logout").permitAll()

                        .requestMatchers("/ws/**").permitAll()

                        .requestMatchers(HttpMethod.GET, "/api/v1/onboarding/options").permitAll()

                        .requestMatchers(HttpMethod.POST, "/api/v1/admin/auth/login").permitAll()
                        .requestMatchers("/api/v1/public/**").permitAll()

                        .requestMatchers(HttpMethod.GET, "/api/v1/subscriptions/plans").permitAll()
                        .requestMatchers("/actuator/health").permitAll()

                        .requestMatchers(HttpMethod.GET, "/api/v1/customer/payments/plans").permitAll()
                        .requestMatchers("/actuator/health").permitAll()


                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/admin/crm/operations/queue",
                                "/api/v1/admin/crm/operations/analytics",
                                "/api/v1/admin/rishta-pipeline",
                                "/api/v1/admin/rishta-pipeline/summary",
                                "/api/v1/admin/rishta-pipeline/kanban",
                                "/api/v1/admin/rishta-pipeline/*",
                                "/api/v1/admin/rishta-pipeline/*/milestones",
                                "/api/v1/admin/rishta-pipeline/*/cancellation-review",
                                "/api/v1/admin/fast-matches/families",
                                "/api/v1/admin/fast-matches/suggestions/*",
                                "/api/v1/admin/fast-matches/shortlist")
                        .hasAnyRole("SUPER_ADMIN", "ADMIN", "CRM_AGENT", "OPS_MANAGER")
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/employees")
                        .hasAnyRole("SUPER_ADMIN", "ADMIN", "OPS_MANAGER")
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/auth/me")
                        .hasAnyRole("SUPER_ADMIN", "ADMIN", "CRM_AGENT", "OPS_MANAGER", "VERIFIER", "SUPPORT_AGENT")
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/admin/auth/change-password")
                        .hasAnyRole("SUPER_ADMIN", "ADMIN", "CRM_AGENT", "OPS_MANAGER", "VERIFIER", "SUPPORT_AGENT")
                        .requestMatchers(HttpMethod.POST, "/api/v1/admin/rishta-pipeline/*/cancellation-review")
                        .hasAnyRole("SUPER_ADMIN", "ADMIN", "CRM_AGENT", "OPS_MANAGER")
                        .requestMatchers("/api/v1/admin/**")
                        .hasAnyRole("SUPER_ADMIN", "ADMIN", "CRM_AGENT", "VERIFIER", "SUPPORT_AGENT")

                        .anyRequest().authenticated()
                )
                .addFilterBefore(
                        jwtAuthenticationFilter,
                        org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter.class
                )
                .build();
    }
}
