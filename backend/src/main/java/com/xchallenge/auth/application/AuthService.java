package com.xchallenge.auth.application;

import com.xchallenge.auth.infrastructure.security.AccessToken;
import com.xchallenge.auth.infrastructure.security.JwtService;
import com.xchallenge.users.application.UserAccount;
import com.xchallenge.users.application.UserAccountService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Register, login and logout use cases. Password hashing happens here and only here (constitution IV); the
 * users module receives the hash. Logs business events by user id only, never email, password or tokens (Q21).
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserAccountService accounts;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokens;
    private final JwtService jwtService;

    public AuthService(
            UserAccountService accounts,
            PasswordEncoder passwordEncoder,
            RefreshTokenService refreshTokens,
            JwtService jwtService) {
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
        this.refreshTokens = refreshTokens;
        this.jwtService = jwtService;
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

    private AuthResult openSession(UserAccount account) {
        String refreshToken = refreshTokens.issue(account.id());
        AccessToken accessToken = jwtService.issue(account.id());
        return new AuthResult(accessToken.value(), accessToken.expiresInSeconds(), refreshToken, account);
    }
}
