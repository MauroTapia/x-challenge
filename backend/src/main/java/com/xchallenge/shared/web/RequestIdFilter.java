package com.xchallenge.shared.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Gives every request a correlation id (constitution, rule XI.1). Runs before Spring Security, so 401 and 403
 * responses carry it too. The id comes from {@code X-Request-Id} when valid, otherwise a new UUID. It goes to
 * the MDC for logging and back to the client in the response header, and the MDC is cleared afterwards.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestIdFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RequestIdFilter.class);

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String incoming = request.getHeader(RequestId.HEADER);
        boolean valid = incoming != null && RequestId.VALID.matcher(incoming).matches();
        String id = valid ? incoming : UUID.randomUUID().toString();

        MDC.put(RequestId.MDC_KEY, id);
        response.setHeader(RequestId.HEADER, id);
        try {
            if (incoming != null && !valid) {
                // The rejected value is never logged: it is untrusted input (log injection).
                log.warn("Replaced invalid X-Request-Id");
            }
            chain.doFilter(request, response);
        } finally {
            MDC.remove(RequestId.MDC_KEY);
        }
    }
}
