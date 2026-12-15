package com.xchallenge.auth.application;

import com.xchallenge.auth.domain.RefreshToken;
import com.xchallenge.auth.infrastructure.RefreshTokenRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Refresh-token sessions (research R4, R5; data-model.md). Only the SHA-256 of a token is stored; the raw value
 * is returned once, for the cookie, and never logged.
 */
@Service
public class RefreshTokenService {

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

    private String store(UUID userId, UUID familyId) {
        Instant now = clock.instant();
        String raw = generator.newToken();
        tokens.save(RefreshToken.issue(userId, familyId, generator.hash(raw), now.plus(ttl), now));
        return raw;
    }
}
