package com.xchallenge.users.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.xchallenge.support.IntegrationTest;
import com.xchallenge.users.domain.User;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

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

    @Test
    void should_load_a_user_by_username_ignoring_case_and_return_it_as_typed() {
        User saved = users.saveAndFlush(User.register("Ada_L", "ada@example.com", "$2a$10$hash", "Ada", NOW));
        users.saveAndFlush(User.register("AdaXL", "other@example.com", "$2a$10$hash", "Other", NOW));

        assertThat(users.findByUsernameIgnoreCase("aDA_l")).get().satisfies(found -> {
            assertThat(found.getId()).isEqualTo(saved.getId());
            assertThat(found.getUsername()).isEqualTo("Ada_L");
        });
        assertThat(users.findByUsernameIgnoreCase("grace")).isEmpty();
    }

    // UserAccountService maps a lost registration race by these constraint names (research R2)
    @Test
    void should_report_the_email_index_name_when_an_email_is_taken_with_other_case() {
        users.saveAndFlush(User.register("ada", "ada@example.com", "$2a$10$hash", "Ada", NOW));
        User clash = User.register("grace", "ADA@example.com", "$2a$10$hash", "Grace", NOW);

        assertThatThrownBy(() -> users.saveAndFlush(clash))
                .isInstanceOf(DataIntegrityViolationException.class)
                .cause()
                .isInstanceOfSatisfying(
                        ConstraintViolationException.class,
                        e -> assertThat(e.getConstraintName()).isEqualTo("users_email_lower_uk"));
    }

    @Test
    void should_report_the_username_index_name_when_a_username_is_taken_with_other_case() {
        users.saveAndFlush(User.register("Ada", "ada@example.com", "$2a$10$hash", "Ada", NOW));
        User clash = User.register("ADA", "grace@example.com", "$2a$10$hash", "Grace", NOW);

        assertThatThrownBy(() -> users.saveAndFlush(clash))
                .isInstanceOf(DataIntegrityViolationException.class)
                .cause()
                .isInstanceOfSatisfying(
                        ConstraintViolationException.class,
                        e -> assertThat(e.getConstraintName()).isEqualTo("users_username_lower_uk"));
    }
}
