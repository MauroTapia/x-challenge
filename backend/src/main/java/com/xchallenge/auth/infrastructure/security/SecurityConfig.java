package com.xchallenge.auth.infrastructure.security;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Stateless API security. Everything requires authentication except the public allowlist below
 * (constitution, rule IV). Owned by the auth lane: other lanes request changes, they do not edit it in passing.
 *
 * <p>{@link JwtAuthenticationFilter} runs before {@code UsernamePasswordAuthenticationFilter}: it makes every
 * request anonymous, a user, or a 401, public routes included (research R6, Q3).
 */
@Configuration
public class SecurityConfig {

    private static final String API = "/api/v1";

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http, ProblemSecurityHandlers problemHandlers, JwtService jwtService) throws Exception {
        return http
                // Bearer tokens are not sent automatically by browsers; the refresh cookie is SameSite=Strict.
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> {})
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(
                        e -> e.authenticationEntryPoint(problemHandlers).accessDeniedHandler(problemHandlers))
                .authorizeHttpRequests(auth -> auth.requestMatchers(
                                HttpMethod.POST,
                                API + "/auth/register",
                                API + "/auth/login",
                                API + "/auth/refresh",
                                // authenticated by the refresh cookie, so it works with an expired bearer (Q2)
                                API + "/auth/logout")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, API + "/users/me")
                        .authenticated()
                        .requestMatchers(HttpMethod.GET, API + "/users", API + "/users/**")
                        .permitAll()
                        // getTweet is public in the contract (research R7); /tweets/{id}/... stays protected
                        .requestMatchers(HttpMethod.GET, API + "/tweets/*")
                        .permitAll()
                        .requestMatchers(
                                "/actuator/health",
                                "/openapi.yaml",
                                "/swagger-ui.html",
                                "/swagger-ui/**",
                                "/v3/api-docs/**")
                        .permitAll()
                        .anyRequest()
                        .authenticated())
                .addFilterBefore(
                        new JwtAuthenticationFilter(jwtService, problemHandlers),
                        UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(@Value("${app.cors.allowed-origins}") List<String> allowedOrigins) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(allowedOrigins);
        config.setAllowedMethods(List.of("GET", "POST", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Request-Id"));
        config.setExposedHeaders(List.of("X-Request-Id", "Location"));
        config.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration(API + "/**", config);
        return source;
    }
}
