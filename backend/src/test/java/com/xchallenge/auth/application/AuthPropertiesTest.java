package com.xchallenge.auth.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class AuthPropertiesTest {

    private static final String SECRET_32_ASCII = "0123456789abcdef0123456789abcdef";

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(AuthProperties.class)
    static class Config {}

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
            .withUserConfiguration(Config.class)
            .withPropertyValues(
                    "app.auth.access-token-ttl=PT15M",
                    "app.auth.refresh-token-ttl=P7D",
                    "app.auth.cookie-secure=false");

    @Test
    void should_bind_the_secret_ttls_and_cookie_flag() {
        runner.withPropertyValues("app.auth.jwt-secret=" + SECRET_32_ASCII).run(context -> {
            AuthProperties properties = context.getBean(AuthProperties.class);
            assertThat(properties.jwtSecret()).isEqualTo(SECRET_32_ASCII);
            assertThat(properties.accessTokenTtl()).isEqualTo(Duration.ofMinutes(15));
            assertThat(properties.refreshTokenTtl()).isEqualTo(Duration.ofDays(7));
            assertThat(properties.cookieSecure()).isFalse();
        });
    }

    @Test
    void should_default_to_secure_cookies() {
        new ApplicationContextRunner()
                .withUserConfiguration(Config.class)
                .withPropertyValues(
                        "app.auth.jwt-secret=" + SECRET_32_ASCII,
                        "app.auth.access-token-ttl=PT15M",
                        "app.auth.refresh-token-ttl=P7D")
                .run(context -> assertThat(context.getBean(AuthProperties.class).cookieSecure())
                        .isTrue());
    }

    @Test
    void should_fail_start_up_with_a_readable_message_when_the_secret_is_shorter_than_32_bytes() {
        runner.withPropertyValues("app.auth.jwt-secret=" + SECRET_32_ASCII.substring(1))
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .rootCause()
                            .hasMessageContaining("JWT_SECRET")
                            .hasMessageContaining("at least 32 bytes")
                            .hasMessageNotContaining(SECRET_32_ASCII.substring(1));
                });
    }

    @Test
    void should_count_the_secret_in_utf8_bytes_not_characters() {
        String sixteenTwoByteChars = "é".repeat(16); // 16 chars, 32 bytes

        runner.withPropertyValues("app.auth.jwt-secret=" + sixteenTwoByteChars)
                .run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    void should_fail_start_up_when_the_secret_is_missing() {
        runner.run(context -> assertThat(context).hasFailed());
    }
}
