package com.xchallenge.auth.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.xchallenge.auth.domain.RefreshToken;
import com.xchallenge.auth.domain.RevokedReason;
import com.xchallenge.support.IntegrationTest;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** The conditional updates behind rotation, logout and reuse (research R5). */
class RefreshTokenRepositoryIT extends IntegrationTest {

    private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");
    private static final Instant IN_7_DAYS = NOW.plus(Duration.ofDays(7));

    @Autowired
    RefreshTokenRepository tokens;

    @Autowired
    TransactionTemplate tx;

    @Autowired
    JdbcTemplate jdbc;

    private UUID userId;

    @BeforeEach
    void createUser() {
        userId = UUID.randomUUID();
        jdbc.update(
                "insert into users (id, username, email, password_hash, display_name) values (?, ?, ?, ?, ?)",
                userId,
                "repo_" + userId.toString().substring(0, 8),
                userId + "@repo.test",
                "$2a$10$hash",
                "Repo test");
    }

    @AfterEach
    void deleteUser() {
        jdbc.update("delete from users where id = ?", userId); // cascades to refresh_tokens
    }

    @Test
    void should_rotate_an_active_token_once() {
        RefreshToken token = save(UUID.randomUUID(), IN_7_DAYS);

        assertThat(rotate(token.getTokenHash(), NOW)).isEqualTo(1);
        assertThat(rotate(token.getTokenHash(), NOW.plusSeconds(1))).isZero();

        RefreshToken stored = tokens.findByTokenHash(token.getTokenHash()).orElseThrow();
        assertThat(stored.getRevokedReason()).isEqualTo(RevokedReason.ROTATED);
        assertThat(stored.getRevokedAt()).isEqualTo(NOW);
    }

    @Test
    void should_not_rotate_an_expired_token() {
        RefreshToken token = save(UUID.randomUUID(), NOW.minusSeconds(1));

        assertThat(rotate(token.getTokenHash(), NOW)).isZero();

        RefreshToken stored = tokens.findByTokenHash(token.getTokenHash()).orElseThrow();
        assertThat(stored.getRevokedAt()).isNull();
        assertThat(stored.getRevokedReason()).isNull();
    }

    @Test
    void should_not_rotate_an_unknown_token() {
        assertThat(rotate("0".repeat(64), NOW)).isZero();
    }

    @Test
    void should_revoke_only_the_active_tokens_of_the_family() {
        UUID family = UUID.randomUUID();
        RefreshToken active1 = save(family, IN_7_DAYS);
        RefreshToken active2 = save(family, IN_7_DAYS);
        RefreshToken otherFamily = save(UUID.randomUUID(), IN_7_DAYS);

        int revoked = tx.execute(s -> tokens.revokeActiveInFamily(family, RevokedReason.LOGOUT, NOW));

        assertThat(revoked).isEqualTo(2);
        assertThat(reasonOf(active1)).isEqualTo(RevokedReason.LOGOUT);
        assertThat(reasonOf(active2)).isEqualTo(RevokedReason.LOGOUT);
        assertThat(reasonOf(otherFamily)).isNull();
    }

    @Test
    void should_not_overwrite_the_reason_of_an_already_revoked_token() {
        UUID family = UUID.randomUUID();
        RefreshToken rotated = save(family, IN_7_DAYS);
        rotate(rotated.getTokenHash(), NOW);
        RefreshToken successor = save(family, IN_7_DAYS);
        Instant later = NOW.plusSeconds(60);

        int revoked = tx.execute(s -> tokens.revokeActiveInFamily(family, RevokedReason.REUSE, later));

        assertThat(revoked).isEqualTo(1);
        RefreshToken storedRotated =
                tokens.findByTokenHash(rotated.getTokenHash()).orElseThrow();
        assertThat(storedRotated.getRevokedReason()).isEqualTo(RevokedReason.ROTATED);
        assertThat(storedRotated.getRevokedAt()).isEqualTo(NOW);
        assertThat(reasonOf(successor)).isEqualTo(RevokedReason.REUSE);
    }

    private RefreshToken save(UUID familyId, Instant expiresAt) {
        String hash = (UUID.randomUUID().toString() + UUID.randomUUID()).replace("-", "");
        return tokens.saveAndFlush(RefreshToken.issue(userId, familyId, hash, expiresAt, NOW));
    }

    private int rotate(String tokenHash, Instant now) {
        return tx.execute(s -> tokens.rotateIfActive(tokenHash, now));
    }

    private RevokedReason reasonOf(RefreshToken token) {
        return tokens.findByTokenHash(token.getTokenHash()).orElseThrow().getRevokedReason();
    }
}
