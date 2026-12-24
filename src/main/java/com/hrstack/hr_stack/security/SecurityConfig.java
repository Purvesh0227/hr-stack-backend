package com.hrstack.hr_stack.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.http.HttpMethod;

import java.util.List;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final OrgStatusFilter orgStatusFilter;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter,
                          OrgStatusFilter orgStatusFilter) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.orgStatusFilter = orgStatusFilter;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http) throws Exception {

        http

                // JWT APIs do not need CSRF
                .csrf(csrf -> csrf.disable())

                // Disable default login page
                .formLogin(form -> form.disable())

                // Disable HTTP Basic
                .httpBasic(basic -> basic.disable())

                // JWT is stateless
                .sessionManagement(session ->
                        session.sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS
                        )
                )

                // CORS
                .cors(cors ->
                        cors.configurationSource(
                                corsConfigurationSource()
                        )
                )

                // Not logged in / expired token -> 401 (not 403)
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(
                                new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)
                        )
                )

                // Authorization
                .authorizeHttpRequests(auth -> auth

                        // Swagger
                        .requestMatchers(
                                "/swagger-ui.html",
                                "/swagger-ui/**",
                                "/v3/api-docs/**",
                                "/health"
                        ).permitAll()

                        // Invitation links are opened by people who are not logged in yet
                        .requestMatchers(HttpMethod.GET, "/invitation/validate").permitAll()
                        .requestMatchers(HttpMethod.POST, "/invitation/accept").permitAll()
                        // Employee invite admin APIs (org admin only)
                        .requestMatchers("/employee/invitation/**").hasRole("ADMIN")

                        // Frontend Static Resources (React)

                        .requestMatchers(
                                "/",
                                "/index.html",
                                "/assets/**",
                                "/icons/**",
                                "/manifest.webmanifest",
                                "/registerSW.js",
                                "/sw.js",
                                "/*.css",
                                "/*.js",
                                "/*.ico",
                                "/*.png",
                                "/*.svg"
                        ).permitAll()


                        // Public APIs
                        .requestMatchers(
//                                "/employee/register",
                                "/employee/login",
                                "/employee/forgot-password",
                                "/employee/verify-reset-otp",
                                "/employee/reset-password",
                                "/employee/email-verification/send",
                                "/employee/email-verification/verify",
                                "/s/**",
                                "/employee/email-verification/send-link",
                                "/employee/email-verification/confirm-link",
                                "/employee/login",
                                "/employee/login/verify-otp",
                                "/employee/login/resend-otp",
                                "/employee/google-login",
//                                "/employee/google-signup/start",
//                                "/employee/google-signup/complete",
                                "/public/attendance-qr/**"
                        ).permitAll()

                        .requestMatchers("/public/organization/**").permitAll()


                        // 1. Public: Read only released versions
                        .requestMatchers("/employee/app-releases/public").permitAll()

                        // 2. Admin only: CRUD and Admin View
                        .requestMatchers("/employee/app-releases/admin").hasRole("ADMIN")
                        .requestMatchers(
                                org.springframework.http.HttpMethod.POST, "/employee/app-releases"
                        ).hasRole("ADMIN")
                        .requestMatchers(
                                org.springframework.http.HttpMethod.PUT, "/employee/app-releases/**"
                        ).hasRole("ADMIN")
                        .requestMatchers(
                                org.springframework.http.HttpMethod.DELETE, "/employee/app-releases/**"
                        ).hasRole("ADMIN")

                        // 3. Admin + Employee: General read access
                        .requestMatchers("/employee/app-releases").hasAnyRole("ADMIN", "EMPLOYEE")
                        .requestMatchers("/employee/app-releases/{id}/download").hasAnyRole("ADMIN", "EMPLOYEE")

                        // Support Tickets (Admin + Employee)
                        .requestMatchers("/employee/support/**").hasAnyRole("ADMIN", "EMPLOYEE")

                        .requestMatchers(
//                                "/employee/createAdmin",
                                "/employee/createotp",
                                "/employee/*/request-documents",
                                "/employee/*/activate",
                                "/employee/attendance/qr/sessions",
                                "/employee/attendance/qr/sessions/**",
                                "/employee/analytics"
                        ).hasRole("ADMIN")


                        // =========================================================
                        // ATTENDANCE (Admin + Employee)
                        // =========================================================

                        .requestMatchers(
                                "/employee/attendance",
                                "/employee/attendance/view",
                                "/employee/attendance/qr/mark"
                        ).hasAnyRole("ADMIN", "EMPLOYEE")

                        //organization
                        .requestMatchers("/organization/me").authenticated()
                        .requestMatchers("/organization/**").hasRole("SYSTEM_ADMIN")

                        // =========================================================
                        // HOLIDAYS (Admin write, Admin + Employee read)
                        // =========================================================

                        .requestMatchers(
                                HttpMethod.GET,
                                "/employee/holidays",
                                "/employee/holidays/upcoming"
                        ).hasAnyRole("ADMIN", "EMPLOYEE")

                        .requestMatchers(
                                "/employee/holidays/**"
                        ).hasRole("ADMIN")

                        // ATTENDANCE CORRECTIONS (Employee submit + mine; Admin review)

                        .requestMatchers(
                                "/employee/attendance/corrections/upload-url",
                                "/employee/attendance/corrections/mine"
                        ).hasRole("EMPLOYEE")

                        .requestMatchers(
                                "/employee/attendance/corrections",
                                "/employee/attendance/corrections/**"
                        ).hasAnyRole("ADMIN", "EMPLOYEE")

                        // =========================================================
                        // PROFILE CHANGE REQUESTS (TASK 092)
                        // =========================================================
                        .requestMatchers(
                                "/employee/profile/personal",
                                "/employee/profile/change-request"
                        ).hasAnyRole("ADMIN", "EMPLOYEE")

                        .requestMatchers(
                                "/employee/profile/change-requests",
                                "/employee/profile/change-requests/**"
                        ).hasRole("ADMIN")

                        // =========================================================
                        // LEAVES (TASK 089)
                        // =========================================================
                        .requestMatchers(
                                "/employee/leaves/balances",
                                "/employee/leaves/mine"
                        ).hasRole("EMPLOYEE")

                        .requestMatchers(
                                "/employee/leaves",
                                "/employee/leaves/**"
                        ).hasAnyRole("ADMIN", "EMPLOYEE")

                        // All remaining APIs
                        .anyRequest().authenticated()
                )

                // JWT filter
                .addFilterBefore(
                        jwtAuthenticationFilter,
                        UsernamePasswordAuthenticationFilter.class
                )

                // JWT filter
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(orgStatusFilter, JwtAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {

        CorsConfiguration configuration =
                new CorsConfiguration();

        configuration.setAllowedOrigins(
                List.of(
                        "http://localhost:5173",
                        "https://purvesh0227.github.io"
                )
        );

        configuration.setAllowedMethods(
                List.of(
                        "GET",
                        "POST",
                        "PUT",
                        "PATCH",
                        "DELETE",
                        "OPTIONS"
                )
        );

        configuration.setAllowedHeaders(
                List.of("*")
        );

        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source =
                new UrlBasedCorsConfigurationSource();

        source.registerCorsConfiguration(
                "/**",
                configuration
        );

        return source;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}