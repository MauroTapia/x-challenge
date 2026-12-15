package com.xchallenge.auth.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.xchallenge.auth.infrastructure.security.JwtService;
import com.xchallenge.users.application.UserAccount;
import com.xchallenge.users.application.UserAccountService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(OutputCaptureExtension.class)
class AuthServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");
    private static final AuthProperties PROPERTIES =
            new AuthProperties("0123456789abcdef0123456789abcdef", Duration.ofMinutes(15), Duration.ofDays(7), true);
    private static final UserAccount ADA = new UserAccount(UUID.randomUUID(), "Ada_L", "Ada");

    private final UserAccountService accounts = mock(UserAccountService.class);
    private final RefreshTokenService refreshTokens = mock(RefreshTokenService.class);
    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4); // low cost: tests only
    private final JwtService jwt = new JwtService(PROPERTIES, Clock.fixed(NOW, ZoneOffset.UTC));
    private final AuthService service = new AuthService(accounts, encoder, refreshTokens, jwt);

    @Test
    void should_hash_the_password_create_the_account_and_open_a_session(CapturedOutput output) {
        when(accounts.register(eq("Ada_L"), eq("ada@example.com"), anyString(), eq("Ada")))
                .thenReturn(ADA);
        when(refreshTokens.issue(ADA.id())).thenReturn("raw-refresh-token");

        AuthResult result = service.register("ada@example.com", "correct horse", "Ada_L", "Ada");

        ArgumentCaptor<String> hash = ArgumentCaptor.forClass(String.class);
        verify(accounts).register(eq("Ada_L"), eq("ada@example.com"), hash.capture(), eq("Ada"));
        assertThat(hash.getValue()).startsWith("$2a$").isNotEqualTo("correct horse");
        assertThat(encoder.matches("correct horse", hash.getValue())).isTrue();
        assertThat(result.user()).isEqualTo(ADA);
        assertThat(result.refreshToken()).isEqualTo("raw-refresh-token");
        assertThat(result.expiresInSeconds()).isEqualTo(900);
        assertThat(jwt.verify(result.accessToken())).contains(ADA.id());
        assertThat(output).contains("user registered userId=" + ADA.id());
        assertThat(output).doesNotContain("ada@example.com", "correct horse", "raw-refresh-token");
    }

    @Test
    void should_not_reveal_tokens_in_its_string_form() {
        AuthResult result = new AuthResult("eyJ-secret-access", 900, "secret-refresh-value", ADA);

        assertThat(result.toString())
                .doesNotContain("eyJ-secret-access", "secret-refresh-value")
                .contains("Ada_L");
    }
}
