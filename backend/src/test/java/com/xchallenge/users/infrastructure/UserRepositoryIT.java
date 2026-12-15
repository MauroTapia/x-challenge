package com.xchallenge.users.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.xchallenge.support.IntegrationTest;
import com.xchallenge.users.domain.User;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class UserRepositoryIT extends IntegrationTest {

    private static final Instant NOW = Instant.parse("2026-12-15T10:00:00.123456Z");

    @Autowired
    UserRepository users;

    @AfterEach
    void cleanUp() {
        users.deleteAll();
    }

    @Test
    void should_store_a_new_user_and_read_it_back_with_its_generated_id() {
        User saved =
                users.saveAndFlush(User.register("Ada_Lovelace", "  Ada@Example.COM ", "$2a$10$hash", "  Ada  ", NOW));

        assertThat(saved.getId()).isNotNull();
        User found = users.findById(saved.getId()).orElseThrow();
        assertThat(found.getUsername()).isEqualTo("Ada_Lovelace");
        assertThat(found.getEmail()).isEqualTo("ada@example.com");
        assertThat(found.getPasswordHash()).isEqualTo("$2a$10$hash");
        assertThat(found.getDisplayName()).isEqualTo("Ada");
        assertThat(found.getBio()).isEmpty();
        assertThat(found.getCreatedAt()).isEqualTo(NOW.truncatedTo(ChronoUnit.MICROS));
    }

    @Test
    void should_find_existing_email_ignoring_case() {
        users.saveAndFlush(User.register("ada", "ada@example.com", "$2a$10$hash", "Ada", NOW));

        assertThat(users.existsByEmailIgnoreCase("ADA@Example.com")).isTrue();
        assertThat(users.existsByEmailIgnoreCase("grace@example.com")).isFalse();
    }

    @Test
    void should_find_existing_username_ignoring_case() {
        users.saveAndFlush(User.register("Ada", "ada@example.com", "$2a$10$hash", "Ada", NOW));

        assertThat(users.existsByUsernameIgnoreCase("aDA")).isTrue();
        assertThat(users.existsByUsernameIgnoreCase("grace")).isFalse();
    }

    @Test
    void should_load_a_user_by_email_ignoring_case() {
        User saved = users.saveAndFlush(User.register("ada", "ada@example.com", "$2a$10$hash", "Ada", NOW));

        assertThat(users.findByEmailIgnoreCase("Ada@EXAMPLE.com"))
                .get()
                .extracting(User::getId)
                .isEqualTo(saved.getId());
        assertThat(users.findByEmailIgnoreCase("grace@example.com")).isEmpty();
    }
}
