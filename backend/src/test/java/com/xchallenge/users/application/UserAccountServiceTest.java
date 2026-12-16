package com.xchallenge.users.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.xchallenge.shared.error.ConflictException;
import com.xchallenge.shared.error.FieldError;
import com.xchallenge.users.domain.User;
import com.xchallenge.users.infrastructure.UserRepository;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;

class UserAccountServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");
    private static final FieldError EMAIL_TAKEN = new FieldError("email", "already taken");
    private static final FieldError USERNAME_TAKEN = new FieldError("username", "already taken");

    private final UserRepository users = mock(UserRepository.class);
    private final UserAccountService service = new UserAccountService(users, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void should_save_the_new_user_with_the_clock_time_and_return_its_account() {
        when(users.saveAndFlush(any(User.class))).thenAnswer(call -> call.getArgument(0));

        UserAccount account = service.register("Ada_L", " Ada@Example.com ", "$2a$10$hash", " Ada ");

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo("ada@example.com");
        assertThat(saved.getValue().getCreatedAt()).isEqualTo(NOW);
        assertThat(account.username()).isEqualTo("Ada_L");
        assertThat(account.displayName()).isEqualTo("Ada");
    }

    @Test
    void should_check_the_normalised_email() {
        when(users.saveAndFlush(any(User.class))).thenAnswer(call -> call.getArgument(0));

        service.register("ada", "  ADA@example.com ", "$2a$10$hash", "Ada");

        verify(users).existsByEmailIgnoreCase("ada@example.com");
    }

    @Test
    void should_report_both_fields_when_email_and_username_are_taken() {
        when(users.existsByEmailIgnoreCase("ada@example.com")).thenReturn(true);
        when(users.existsByUsernameIgnoreCase("ada")).thenReturn(true);

        assertThatThrownBy(() -> service.register("ada", "ada@example.com", "$2a$10$hash", "Ada"))
                .isInstanceOfSatisfying(
                        ConflictException.class,
                        e -> assertThat(e.errors()).containsExactly(EMAIL_TAKEN, USERNAME_TAKEN));
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void should_report_only_the_username_when_only_it_is_taken() {
        when(users.existsByUsernameIgnoreCase("ada")).thenReturn(true);

        assertThatThrownBy(() -> service.register("ada", "ada@example.com", "$2a$10$hash", "Ada"))
                .isInstanceOfSatisfying(
                        ConflictException.class, e -> assertThat(e.errors()).containsExactly(USERNAME_TAKEN));
    }

    @Test
    void should_map_a_lost_race_on_the_email_index_to_the_same_conflict() {
        when(users.saveAndFlush(any(User.class))).thenThrow(uniqueViolation("users_email_lower_uk"));

        assertThatThrownBy(() -> service.register("ada", "ada@example.com", "$2a$10$hash", "Ada"))
                .isInstanceOfSatisfying(ConflictException.class, e -> {
                    assertThat(e.errors()).containsExactly(EMAIL_TAKEN);
                    assertThat(e).hasMessage("Email or username already taken");
                });
    }

    @Test
    void should_map_a_lost_race_on_the_username_index_to_the_same_conflict() {
        when(users.saveAndFlush(any(User.class))).thenThrow(uniqueViolation("users_username_lower_uk"));

        assertThatThrownBy(() -> service.register("ada", "ada@example.com", "$2a$10$hash", "Ada"))
                .isInstanceOfSatisfying(
                        ConflictException.class, e -> assertThat(e.errors()).containsExactly(USERNAME_TAKEN));
    }

    @Test
    void should_rethrow_a_violation_of_any_other_constraint() {
        DataIntegrityViolationException other = uniqueViolation("users_username_format");
        when(users.saveAndFlush(any(User.class))).thenThrow(other);

        assertThatThrownBy(() -> service.register("ada", "ada@example.com", "$2a$10$hash", "Ada"))
                .isSameAs(other);
    }

    @Test
    void should_find_credentials_by_normalised_email() {
        User ada = User.register("ada", "ada@example.com", "$2a$10$hash", "Ada", NOW);
        when(users.findByEmailIgnoreCase("ada@example.com")).thenReturn(Optional.of(ada));

        assertThat(service.findCredentialsByEmail(" ADA@example.com "))
                .get()
                .extracting(UserCredentials::passwordHash)
                .isEqualTo("$2a$10$hash");
    }

    @Test
    void should_find_no_credentials_for_an_unknown_email() {
        assertThat(service.findCredentialsByEmail("nobody@example.com")).isEmpty();
    }

    @Test
    void should_find_an_account_by_id() {
        User ada = User.register("Ada_L", "ada@example.com", "$2a$10$hash", "Ada", NOW);
        UUID id = UUID.randomUUID();
        when(users.findById(id)).thenReturn(Optional.of(ada));

        assertThat(service.findAccount(id)).get().satisfies(account -> {
            assertThat(account.username()).isEqualTo("Ada_L");
            assertThat(account.displayName()).isEqualTo("Ada");
        });
        assertThat(service.findAccount(UUID.randomUUID())).isEmpty();
    }

    @Test
    void should_find_an_account_by_username() {
        User ada = User.register("Ada_L", "ada@example.com", "$2a$10$hash", "Ada", NOW);
        when(users.findByUsernameIgnoreCase("ada_l")).thenReturn(Optional.of(ada));

        assertThat(service.findAccountByUsername("ada_l")).get().satisfies(account -> {
            assertThat(account.username()).isEqualTo("Ada_L");
            assertThat(account.displayName()).isEqualTo("Ada");
        });
        assertThat(service.findAccountByUsername("nobody")).isEmpty();
    }

    private static DataIntegrityViolationException uniqueViolation(String constraint) {
        var cause = new org.hibernate.exception.ConstraintViolationException(
                "duplicate key value violates unique constraint", new SQLException("23505"), constraint);
        return new DataIntegrityViolationException("could not execute statement", cause);
    }
}
