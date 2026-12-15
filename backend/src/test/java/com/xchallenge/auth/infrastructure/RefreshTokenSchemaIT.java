package com.xchallenge.auth.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.xchallenge.support.IntegrationTest;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/** The refresh-token family migration (data-model.md, R13): revoked_at and revoked_reason move together. */
class RefreshTokenSchemaIT extends IntegrationTest {

    private static final Timestamp NOW = Timestamp.from(Instant.parse("2026-12-15T10:00:00Z"));
    private static final Timestamp LATER = Timestamp.from(Instant.parse("2026-12-22T10:00:00Z"));

    @Autowired
    JdbcTemplate jdbc;

    private UUID userId;

    @BeforeEach
    void createUser() {
        userId = UUID.randomUUID();
        jdbc.update(
                "insert into users (id, username, email, password_hash, display_name) values (?, ?, ?, ?, ?)",
                userId,
                "schema_" + userId.toString().substring(0, 8),
                userId + "@schema.test",
                "$2a$10$hash",
                "Schema test");
    }

    @AfterEach
    void deleteUser() {
        jdbc.update("delete from users where id = ?", userId); // cascades to refresh_tokens
    }

    @Test
    void should_accept_an_active_token_and_a_revoked_one_with_its_reason() {
        insert(null, null);
        insert(NOW, "ROTATED");
        insert(NOW, "LOGOUT");
        insert(NOW, "REUSE");

        assertThat(jdbc.queryForObject("select count(*) from refresh_tokens where user_id = ?", Long.class, userId))
                .isEqualTo(4);
    }

    @Test
    void should_reject_revoked_at_without_a_reason() {
        assertThatThrownBy(() -> insert(NOW, null))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("refresh_tokens_revoked_consistent");
    }

    @Test
    void should_reject_a_reason_without_revoked_at() {
        assertThatThrownBy(() -> insert(null, "LOGOUT"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("refresh_tokens_revoked_consistent");
    }

    @Test
    void should_reject_an_unknown_reason() {
        assertThatThrownBy(() -> insert(NOW, "EXPIRED"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("refresh_tokens_revoked_reason_values");
    }

    @Test
    void should_require_a_family() {
        assertThatThrownBy(() -> jdbc.update(
                        "insert into refresh_tokens (user_id, token_hash, expires_at) values (?, ?, ?)",
                        userId,
                        randomHash(),
                        LATER))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("family_id");
    }

    private void insert(Timestamp revokedAt, String reason) {
        jdbc.update(
                "insert into refresh_tokens (user_id, family_id, token_hash, expires_at, revoked_at, revoked_reason)"
                        + " values (?, ?, ?, ?, ?, ?)",
                userId,
                UUID.randomUUID(),
                randomHash(),
                LATER,
                revokedAt,
                reason);
    }

    private static String randomHash() {
        return (UUID.randomUUID().toString() + UUID.randomUUID()).replace("-", "");
    }
}
