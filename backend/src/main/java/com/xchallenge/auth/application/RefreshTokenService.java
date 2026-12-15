package com.xchallenge.auth.application;

import com.xchallenge.auth.domain.RefreshToken;
import com.xchallenge.auth.domain.RevokedReason;
import com.xchallenge.auth.infrastructure.RefreshTokenRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Refresh-token sessions (research R4, R5; data-model.md). Only the SHA-256 of a token is stored; the raw value
 * is returned once, for the cookie, and never logged.
 */
@Service
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);

    private final RefreshTokenRepository tokens;
    private final RefreshTokenGenerator generator;
    private final Duration ttl;
    private final Clock clock;

    public RefreshTokenService(
            RefreshTokenRepository tokens, RefreshTokenGenerator generator, AuthProperties properties, Clock clock) {
        this.tokens = tokens;
        this.generator = generator;
        this.ttl = properties.refreshTokenTtl();
        this.clock = clock;
    }

    /** Opens a new session (family) for {@code userId}: login and register. Returns the raw token. */
    @Transactional
    public String issue(UUID userId) {
        return store(userId, UUID.randomUUID());
    }

    /**
     * Ends the session of the cookie's token: every still-active token of its family becomes {@code LOGOUT}.
     * Never fails (Q2): no token, an unknown one or one already revoked change nothing.
     */
    @Transactional
    public void logout(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        tokens.findByTokenHash(generator.hash(rawToken)).ifPresent(token -> {
            tokens.revokeActiveInFamily(token.getFamilyId(), RevokedReason.LOGOUT, clock.instant());
            log.info("logout userId={}", token.getUserId());
        });
    }

    private String store(UUID userId, UUID familyId) {
        Instant now = clock.instant();
        String raw = generator.newToken();
        tokens.save(RefreshToken.issue(userId, familyId, generator.hash(raw), now.plus(ttl), now));
        return raw;
    }
}
