package com.xchallenge.auth.api;

import com.xchallenge.auth.application.AuthProperties;
import java.time.Duration;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * The refresh-token cookie (research R10): {@code HttpOnly}, {@code SameSite=Strict}, scoped to
 * {@code /api/v1/auth}, {@code Max-Age} = refresh TTL, {@code Secure} unless {@code COOKIE_SECURE=false}.
 */
@Component
public class RefreshCookies {

    public static final String NAME = "refresh_token";
    static final String PATH = "/api/v1/auth";

    private final Duration maxAge;
    private final boolean secure;

    public RefreshCookies(AuthProperties properties) {
        this.maxAge = properties.refreshTokenTtl();
        this.secure = properties.cookieSecure();
    }

    public ResponseCookie issue(String rawToken) {
        return base(rawToken).maxAge(maxAge).build();
    }

    /** Same name, path and attributes with {@code Max-Age=0}, so the browser deletes it. */
    public ResponseCookie clear() {
        return base("").maxAge(Duration.ZERO).build();
    }

    private ResponseCookie.ResponseCookieBuilder base(String value) {
        return ResponseCookie.from(NAME, value)
                .httpOnly(true)
                .secure(secure)
                .sameSite("Strict")
                .path(PATH);
    }
}
