package com.xchallenge.auth.application;

import com.xchallenge.auth.infrastructure.security.AccessToken;
import com.xchallenge.auth.infrastructure.security.JwtService;
import com.xchallenge.shared.error.UnauthorizedException;
import com.xchallenge.users.application.UserAccount;
import com.xchallenge.users.application.UserAccountService;
import com.xchallenge.users.application.UserCredentials;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Register, login and refresh use cases. Password hashing happens here and only here (constitution IV); the
 * users module receives the hash. Logs business events by user id only, never email, password or tokens (Q21).
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    static final String INVALID_CREDENTIALS = "Invalid email or password";

    private final UserAccountService accounts;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokens;
    private final JwtService jwtService;
    /** Checked when the email is unknown, so both failures cost one BCrypt comparison (Q5, research R8). */
    private final String dummyHash;

    public AuthService(
            UserAccountService accounts,
            PasswordEncoder passwordEncoder,
            RefreshTokenService refreshTokens,
            JwtService jwtService) {
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
        this.refreshTokens = refreshTokens;
        this.jwtService = jwtService;
        this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    /**
     * Creates the account and opens its first session, in one transaction: a failed token insert leaves no
     * account behind.
     *
     * @throws com.xchallenge.shared.error.ConflictException if the email and/or username are taken
     */
    @Transactional
    public AuthResult register(String email, String password, String username, String displayName) {
        UserAccount account = accounts.register(username, email, passwordEncoder.encode(password), displayName);
        AuthResult result = openSession(account);
        log.info("user registered userId={}", account.id());
        return result;
    }

    /**
     * Opens a new session (family) for the account with this email and password. Unknown email and wrong
     * password fail the same way, with the same message and one BCrypt comparison each (Q5).
     *
     * @throws UnauthorizedException "Invalid email or password"
     */
    @Transactional
    public AuthResult login(String email, String password) {
        Optional<UserCredentials> credentials = accounts.findCredentialsByEmail(email);
        boolean matches = passwordEncoder.matches(
                password, credentials.map(UserCredentials::passwordHash).orElse(dummyHash));
        if (credentials.isEmpty() || !matches) {
            log.info("login failed");
            throw new UnauthorizedException(INVALID_CREDENTIALS);
        }
        UUID userId = credentials.get().id();
        UserAccount account = accounts.findAccount(userId)
                .orElseThrow(() -> new IllegalStateException("credentials without account: " + userId));
        AuthResult result = openSession(account);
        log.info("login succeeded userId={}", userId);
        return result;
    }

    /**
     * Renews the session of a refresh token: a new access token and the rotated refresh token, or empty if the
     * token was missing, unknown, expired or revoked.
     *
     * <p>Not {@code @Transactional} on purpose (research R5): {@link RefreshTokenService#rotate} commits on its
     * own, so a revocation it makes while rejecting survives the 401 the caller answers.
     */
    public Optional<AuthResult> refresh(String refreshToken) {
        if (!(refreshTokens.rotate(refreshToken) instanceof RotationResult.Rotated rotated)) {
            return Optional.empty();
        }
        UserAccount account = accounts.findAccount(rotated.userId())
                .orElseThrow(() -> new IllegalStateException("refresh token without account: " + rotated.userId()));
        AccessToken accessToken = jwtService.issue(account.id());
        return Optional.of(
                new AuthResult(accessToken.value(), accessToken.expiresInSeconds(), rotated.refreshToken(), account));
    }

    private AuthResult openSession(UserAccount account) {
        String refreshToken = refreshTokens.issue(account.id());
        AccessToken accessToken = jwtService.issue(account.id());
        return new AuthResult(accessToken.value(), accessToken.expiresInSeconds(), refreshToken, account);
    }
}
