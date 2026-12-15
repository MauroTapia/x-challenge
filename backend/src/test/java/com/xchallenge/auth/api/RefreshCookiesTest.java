package com.xchallenge.auth.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.xchallenge.auth.application.AuthProperties;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseCookie;

class RefreshCookiesTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef";

    @Test
    void should_set_the_refresh_cookie_with_every_attribute_when_secure_is_on() {
        ResponseCookie cookie = cookies(true).issue("raw-token");

        assertThat(cookie.getName()).isEqualTo("refresh_token");
        assertThat(cookie.getValue()).isEqualTo("raw-token");
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.isSecure()).isTrue();
        assertThat(cookie.getSameSite()).isEqualTo("Strict");
        assertThat(cookie.getPath()).isEqualTo("/api/v1/auth");
        assertThat(cookie.getMaxAge()).isEqualTo(Duration.ofDays(7));
        assertThat(cookie.toString())
                .contains("Max-Age=604800", "HttpOnly", "Secure", "SameSite=Strict", "Path=/api/v1/auth");
    }

    @Test
    void should_leave_secure_out_when_cookie_secure_is_off() {
        ResponseCookie cookie = cookies(false).issue("raw-token");

        assertThat(cookie.isSecure()).isFalse();
        assertThat(cookie.toString()).doesNotContain("Secure").contains("HttpOnly", "SameSite=Strict");
    }

    @Test
    void should_clear_the_cookie_with_max_age_zero_and_the_same_attributes() {
        ResponseCookie cookie = cookies(true).clear();

        assertThat(cookie.getName()).isEqualTo("refresh_token");
        assertThat(cookie.getValue()).isEmpty();
        assertThat(cookie.getMaxAge()).isZero();
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.isSecure()).isTrue();
        assertThat(cookie.getSameSite()).isEqualTo("Strict");
        assertThat(cookie.getPath()).isEqualTo("/api/v1/auth");
        assertThat(cookie.toString()).contains("Max-Age=0");
    }

    @Test
    void should_clear_without_secure_when_cookie_secure_is_off() {
        assertThat(cookies(false).clear().isSecure()).isFalse();
    }

    private static RefreshCookies cookies(boolean secure) {
        return new RefreshCookies(new AuthProperties(SECRET, Duration.ofMinutes(15), Duration.ofDays(7), secure));
    }
}
