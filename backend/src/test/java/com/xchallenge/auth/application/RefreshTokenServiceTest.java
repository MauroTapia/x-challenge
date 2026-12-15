package com.xchallenge.auth.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.xchallenge.auth.domain.RefreshToken;
import com.xchallenge.auth.domain.RevokedReason;
import com.xchallenge.auth.infrastructure.RefreshTokenRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
class RefreshTokenServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");
    private static final UUID USER = UUID.randomUUID();

    private final RefreshTokenRepository tokens = mock(RefreshTokenRepository.class);
    private final RefreshTokenGenerator generator = new RefreshTokenGenerator();
    private final RefreshTokenService service = new RefreshTokenService(
            tokens,
            generator,
            new AuthProperties("0123456789abcdef0123456789abcdef", Duration.ofMinutes(15), Duration.ofDays(7), true),
            Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void should_store_the_hash_of_a_new_token_that_expires_after_the_refresh_ttl() {
        when(tokens.save(any(RefreshToken.class))).thenAnswer(call -> call.getArgument(0));

        String raw = service.issue(USER);

        ArgumentCaptor<RefreshToken> saved = ArgumentCaptor.forClass(RefreshToken.class);
        verify(tokens).save(saved.capture());
        RefreshToken token = saved.getValue();
        assertThat(raw).matches("^[A-Za-z0-9_-]{43}$");
        assertThat(token.getTokenHash()).isEqualTo(generator.hash(raw)).isNotEqualTo(raw);
        assertThat(token.getUserId()).isEqualTo(USER);
        assertThat(token.getExpiresAt()).isEqualTo(NOW.plus(Duration.ofDays(7)));
        assertThat(token.getCreatedAt()).isEqualTo(NOW);
        assertThat(token.getFamilyId()).isNotNull();
        assertThat(token.getRevokedAt()).isNull();
    }

    @Test
    void should_open_a_new_family_on_every_issue() {
        when(tokens.save(any(RefreshToken.class))).thenAnswer(call -> call.getArgument(0));

        service.issue(USER);
        service.issue(USER);

        ArgumentCaptor<RefreshToken> saved = ArgumentCaptor.forClass(RefreshToken.class);
        verify(tokens, times(2)).save(saved.capture());
        assertThat(saved.getAllValues().get(0).getFamilyId())
                .isNotEqualTo(saved.getAllValues().get(1).getFamilyId());
    }

    @Test
    void should_revoke_the_whole_family_of_the_cookie_token_on_logout(CapturedOutput output) {
        UUID family = UUID.randomUUID();
        String raw = generator.newToken();
        RefreshToken stored = RefreshToken.issue(USER, family, generator.hash(raw), NOW.plusSeconds(60), NOW);
        when(tokens.findByTokenHash(generator.hash(raw))).thenReturn(Optional.of(stored));

        service.logout(raw);

        verify(tokens).revokeActiveInFamily(family, RevokedReason.LOGOUT, NOW);
        assertThat(output).contains("logout userId=" + USER).doesNotContain(raw);
    }

    @Test
    void should_do_nothing_on_logout_for_an_unknown_token() {
        when(tokens.findByTokenHash(any())).thenReturn(Optional.empty());

        service.logout("unknown");

        verify(tokens, never()).revokeActiveInFamily(any(), any(), any());
    }

    @Test
    void should_do_nothing_on_logout_without_a_token() {
        service.logout(null);
        service.logout("");

        verifyNoInteractions(tokens);
    }
}
