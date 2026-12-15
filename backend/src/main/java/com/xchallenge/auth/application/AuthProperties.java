package com.xchallenge.auth.application;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * {@code app.auth.*} (research R3, R10). The JWT secret is used as its UTF-8 bytes for HS256, so it must be at
 * least 32 bytes; a shorter one stops start-up with a message that names the variable but never the value.
 */
@ConfigurationProperties("app.auth")
@Validated
public record AuthProperties(
        @NotBlank String jwtSecret,
        @NotNull Duration accessTokenTtl,
        @NotNull Duration refreshTokenTtl,
        @DefaultValue("true") boolean cookieSecure) {

    public static final int MIN_SECRET_BYTES = 32;

    public AuthProperties {
        if (jwtSecret != null && !jwtSecret.isBlank()) {
            int bytes = jwtSecret.getBytes(StandardCharsets.UTF_8).length;
            if (bytes < MIN_SECRET_BYTES) {
                throw new IllegalArgumentException("app.auth.jwt-secret (JWT_SECRET) must be at least "
                        + MIN_SECRET_BYTES + " bytes in UTF-8, got " + bytes
                        + ". Generate one with: openssl rand -base64 48");
            }
        }
    }

    @Override
    public String toString() {
        // never print the secret, even in a debug dump of the configuration
        return "AuthProperties[jwtSecret=***, accessTokenTtl=" + accessTokenTtl + ", refreshTokenTtl=" + refreshTokenTtl
                + ", cookieSecure=" + cookieSecure + "]";
    }
}
