package com.xchallenge.users.application;

import com.xchallenge.shared.error.ConflictException;
import com.xchallenge.shared.error.FieldError;
import com.xchallenge.users.domain.User;
import com.xchallenge.users.infrastructure.UserRepository;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Accounts as the auth module sees them (research R1). Takes an already hashed password: users never sees a raw
 * one. Returns records, never the {@link User} entity.
 */
@Service
public class UserAccountService {

    static final String CONFLICT_DETAIL = "Email or username already taken";
    static final String TAKEN = "already taken";
    static final String EMAIL_INDEX = "users_email_lower_uk";
    static final String USERNAME_INDEX = "users_username_lower_uk";

    private final UserRepository users;
    private final Clock clock;

    public UserAccountService(UserRepository users, Clock clock) {
        this.users = users;
        this.clock = clock;
    }

    /**
     * Creates the account (research R2). A pre-check reports every clashing field; if a concurrent registration
     * wins the race after the pre-check, the unique index violation is mapped to the same conflict.
     *
     * @throws ConflictException with {@code errors} on {@code email} and/or {@code username}
     */
    @Transactional
    public UserAccount register(String username, String email, String passwordHash, String displayName) {
        String normalizedEmail = User.normalizeEmail(email);
        List<FieldError> taken = new ArrayList<>();
        if (users.existsByEmailIgnoreCase(normalizedEmail)) {
            taken.add(new FieldError("email", TAKEN));
        }
        if (users.existsByUsernameIgnoreCase(username)) {
            taken.add(new FieldError("username", TAKEN));
        }
        if (!taken.isEmpty()) {
            throw new ConflictException(CONFLICT_DETAIL, taken);
        }
        try {
            User user = users.saveAndFlush(
                    User.register(username, normalizedEmail, passwordHash, displayName, clock.instant()));
            return toAccount(user);
        } catch (DataIntegrityViolationException e) {
            throw conflictFor(e).orElseThrow(() -> e);
        }
    }

    @Transactional(readOnly = true)
    public Optional<UserCredentials> findCredentialsByEmail(String email) {
        return users.findByEmailIgnoreCase(User.normalizeEmail(email))
                .map(user -> new UserCredentials(user.getId(), user.getPasswordHash()));
    }

    @Transactional(readOnly = true)
    public Optional<UserAccount> findAccount(UUID id) {
        return users.findById(id).map(UserAccountService::toAccount);
    }

    /**
     * The account with this username, whatever its case (001-auth, Q7), with the username as its owner typed it. For the
     * modules whose routes take a username; they answer 404 when it is empty.
     */
    @Transactional(readOnly = true)
    public Optional<UserAccount> findAccountByUsername(String username) {
        return users.findByUsernameIgnoreCase(username).map(UserAccountService::toAccount);
    }

    private static UserAccount toAccount(User user) {
        return new UserAccount(user.getId(), user.getUsername(), user.getDisplayName());
    }

    /** The conflict for a violated unique index on email or username; empty for any other violation. */
    private static Optional<ConflictException> conflictFor(DataIntegrityViolationException e) {
        String constraint =
                e.getCause() instanceof ConstraintViolationException violation ? violation.getConstraintName() : null;
        if (EMAIL_INDEX.equals(constraint)) {
            return Optional.of(new ConflictException(CONFLICT_DETAIL, List.of(new FieldError("email", TAKEN))));
        }
        if (USERNAME_INDEX.equals(constraint)) {
            return Optional.of(new ConflictException(CONFLICT_DETAIL, List.of(new FieldError("username", TAKEN))));
        }
        return Optional.empty();
    }
}
