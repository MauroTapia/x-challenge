package com.xchallenge.auth.infrastructure.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Classifies every request (research R6, Q3): no {@code Authorization} header → anonymous; a valid bearer → its
 * user in the security context; any other {@code Authorization} (malformed, expired, wrong signature, another
 * scheme) → 401 Problem through the entry point, on public routes too, and the chain stops.
 *
 * <p>Skips {@code /api/v1/auth/**}: those operations never use the bearer (Q2), and a stale token sent with
 * login or refresh must not block it. Not a {@code @Component}: {@link SecurityConfig} creates it, so Spring
 * Boot does not also register it as a plain servlet filter.
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String AUTH_PATHS = "/api/v1/auth/";
    private static final String BEARER = "bearer ";

    private final JwtService jwtService;
    private final AuthenticationEntryPoint entryPoint;

    public JwtAuthenticationFilter(JwtService jwtService, AuthenticationEntryPoint entryPoint) {
        this.jwtService = jwtService;
        this.entryPoint = entryPoint;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return request.getRequestURI().startsWith(request.getContextPath() + AUTH_PATHS);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authorization == null) {
            chain.doFilter(request, response);
            return;
        }
        Optional<UUID> userId = bearerToken(authorization).flatMap(jwtService::verify);
        if (userId.isEmpty()) {
            SecurityContextHolder.clearContext();
            // never echo the token: the entry point writes a generic 401 Problem with the requestId
            entryPoint.commence(request, response, new BadCredentialsException("Invalid access token"));
            return;
        }
        var authentication =
                UsernamePasswordAuthenticationToken.authenticated(new UserPrincipal(userId.get()), null, List.of());
        SecurityContextHolder.getContext().setAuthentication(authentication);
        chain.doFilter(request, response);
    }

    /** The token after a case-insensitive {@code Bearer } scheme; empty for any other header value. */
    private static Optional<String> bearerToken(String authorization) {
        if (authorization.length() <= BEARER.length()
                || !authorization.regionMatches(true, 0, BEARER, 0, BEARER.length())) {
            return Optional.empty();
        }
        return Optional.of(authorization.substring(BEARER.length()).strip()).filter(token -> !token.isEmpty());
    }
}
