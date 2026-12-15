package com.xchallenge.auth.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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

    // --- rotate (research R5; data-model.md "Presenting a token") ------------------------------------------

    @Test
    void should_rotate_an_active_token_into_a_successor_of_the_same_family() {
        UUID family = UUID.randomUUID();
        String raw = generator.newToken();
        when(tokens.rotateIfActive(generator.hash(raw), NOW)).thenReturn(1);
        when(tokens.findByTokenHash(generator.hash(raw)))
                .thenReturn(
                        Optional.of(RefreshToken.issue(USER, family, generator.hash(raw), NOW.plusSeconds(60), NOW)));
        when(tokens.save(any(RefreshToken.class))).thenAnswer(call -> call.getArgument(0));

        RotationResult result = service.rotate(raw);

        assertThat(result).isInstanceOfSatisfying(RotationResult.Rotated.class, rotated -> {
            assertThat(rotated.userId()).isEqualTo(USER);
            assertThat(rotated.refreshToken()).isNotEqualTo(raw).matches("^[A-Za-z0-9_-]{43}$");
        });
        ArgumentCaptor<RefreshToken> successor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(tokens).save(successor.capture());
        assertThat(successor.getValue().getFamilyId()).isEqualTo(family);
        assertThat(successor.getValue().getExpiresAt()).isEqualTo(NOW.plus(Duration.ofDays(7)));
    }

    @Test
    void should_reject_without_touching_the_database_when_there_is_no_cookie() {
        assertThat(service.rotate(null)).isEqualTo(new RotationResult.Rejected(RotationResult.Reason.MISSING));
        assertThat(service.rotate(" ")).isEqualTo(new RotationResult.Rejected(RotationResult.Reason.MISSING));
        verifyNoInteractions(tokens);
    }

    @Test
    void should_classify_an_unknown_token() {
        when(tokens.rotateIfActive(any(), eq(NOW))).thenReturn(0);
        when(tokens.findByTokenHash(any())).thenReturn(Optional.empty());

        assertThat(service.rotate("unknown")).isEqualTo(new RotationResult.Rejected(RotationResult.Reason.UNKNOWN));
        verify(tokens, never()).save(any());
    }

    @Test
    void should_classify_an_active_but_expired_token() {
        String raw = generator.newToken();
        when(tokens.rotateIfActive(generator.hash(raw), NOW)).thenReturn(0);
        when(tokens.findByTokenHash(generator.hash(raw)))
                .thenReturn(Optional.of(
                        RefreshToken.issue(USER, UUID.randomUUID(), generator.hash(raw), NOW, NOW.minusSeconds(60))));

        assertThat(service.rotate(raw)).isEqualTo(new RotationResult.Rejected(RotationResult.Reason.EXPIRED));
        verify(tokens, never()).save(any());
    }

    @Test
    void should_classify_a_revoked_token() {
        String raw = generator.newToken();
        when(tokens.rotateIfActive(generator.hash(raw), NOW)).thenReturn(0);
        when(tokens.findByTokenHash(generator.hash(raw))).thenReturn(Optional.of(revoked(raw, RevokedReason.LOGOUT)));

        assertThat(service.rotate(raw)).isEqualTo(new RotationResult.Rejected(RotationResult.Reason.REVOKED));
        verify(tokens, never()).save(any());
        verify(tokens, never()).revokeActiveInFamily(any(), any(), any());
    }

    @Test
    void should_revoke_the_family_and_warn_when_a_rotated_token_comes_back(CapturedOutput output) {
        String raw = generator.newToken();
        RefreshToken rotated = revoked(raw, RevokedReason.ROTATED);
        when(tokens.rotateIfActive(generator.hash(raw), NOW)).thenReturn(0);
        when(tokens.findByTokenHash(generator.hash(raw))).thenReturn(Optional.of(rotated));
        when(tokens.revokeActiveInFamily(rotated.getFamilyId(), RevokedReason.REUSE, NOW))
                .thenReturn(1);

        assertThat(service.rotate(raw)).isEqualTo(new RotationResult.Rejected(RotationResult.Reason.REUSED));
        verify(tokens).revokeActiveInFamily(rotated.getFamilyId(), RevokedReason.REUSE, NOW);
        assertThat(output)
                .contains("WARN")
                .contains("refresh token reuse detected userId=" + USER + " familyId=" + rotated.getFamilyId())
                .doesNotContain(raw, generator.hash(raw));
    }

    @Test
    void should_not_warn_again_when_the_rotated_token_finds_nothing_left_to_revoke(CapturedOutput output) {
        String raw = generator.newToken();
        RefreshToken rotated = revoked(raw, RevokedReason.ROTATED);
        when(tokens.rotateIfActive(generator.hash(raw), NOW)).thenReturn(0);
        when(tokens.findByTokenHash(generator.hash(raw))).thenReturn(Optional.of(rotated));
        when(tokens.revokeActiveInFamily(rotated.getFamilyId(), RevokedReason.REUSE, NOW))
                .thenReturn(0);

        assertThat(service.rotate(raw)).isEqualTo(new RotationResult.Rejected(RotationResult.Reason.REUSED));
        assertThat(output).doesNotContain("reuse detected");
    }

    @Test
    void should_reject_a_token_revoked_for_reuse_silently(CapturedOutput output) {
        String raw = generator.newToken();
        when(tokens.rotateIfActive(generator.hash(raw), NOW)).thenReturn(0);
        when(tokens.findByTokenHash(generator.hash(raw))).thenReturn(Optional.of(revoked(raw, RevokedReason.REUSE)));

        assertThat(service.rotate(raw)).isEqualTo(new RotationResult.Rejected(RotationResult.Reason.REVOKED));
        verify(tokens, never()).revokeActiveInFamily(any(), any(), any());
        assertThat(output).doesNotContain("WARN");
    }

    @Test
    void should_not_reveal_the_new_token_in_its_string_form() {
        assertThat(new RotationResult.Rotated(USER, "secret-successor-token").toString())
                .doesNotContain("secret-successor-token");
    }

    /** A token as the database returns it after a revocation (the entity has no mutators). */
    private RefreshToken revoked(String raw, RevokedReason reason) {
        RefreshToken token = RefreshToken.issue(USER, UUID.randomUUID(), generator.hash(raw), NOW.plusSeconds(60), NOW);
        org.springframework.test.util.ReflectionTestUtils.setField(token, "revokedAt", NOW.minusSeconds(1));
        org.springframework.test.util.ReflectionTestUtils.setField(token, "revokedReason", reason);
        return token;
    }
}
