package com.xchallenge.auth.application;

import com.xchallenge.auth.domain.RefreshToken;
import com.xchallenge.auth.domain.RevokedReason;
import com.xchallenge.auth.infrastructure.RefreshTokenRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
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
        return store(userId, UUID.randomUUID(), clock.instant());
    }

    /**
     * Presents a refresh token (research R5), all in one transaction:
     *
     * <ol>
     *   <li>a conditional update marks the token {@code ROTATED} only if it is active and not expired; its row lock
     *       makes exactly one of two concurrent presentations win (Q14);
     *   <li>if it won, a successor is stored in the same family with a fresh {@code expires_at} (sliding, Q9);
     *   <li>if not, the token is read back to say why: unknown, expired (never rotated, Q14), revoked by logout or
     *       reuse (silent, Q23), or {@code ROTATED}: reuse, which revokes every active token of its family with
     *       {@code REUSE} and logs one WARN if that revoked anything (Q1, Q24).
     * </ol>
     *
     * A rejection is returned, not thrown, so the caller answers 401 only after this transaction commits.
     */
    @Transactional
    public RotationResult rotate(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return new RotationResult.Rejected(RotationResult.Reason.MISSING);
        }
        String hash = generator.hash(rawToken);
        Instant now = clock.instant(); // one instant: revoked_at of the old token = created_at of its successor
        if (tokens.rotateIfActive(hash, now) == 1) {
            RefreshToken rotated = tokens.findByTokenHash(hash).orElseThrow();
            String successor = store(rotated.getUserId(), rotated.getFamilyId(), now);
            return new RotationResult.Rotated(rotated.getUserId(), successor);
        }
        RotationResult.Reason reason = classify(tokens.findByTokenHash(hash), now);
        log.debug("refresh rejected: {}", reason);
        return new RotationResult.Rejected(reason);
    }

    /**
     * Why a token that did not rotate was refused; reads the row in the same transaction as the update. A reused
     * token revokes its family here, so the revocation commits with this transaction before the caller's 401.
     */
    private RotationResult.Reason classify(Optional<RefreshToken> stored, Instant now) {
        if (stored.isEmpty()) {
            return RotationResult.Reason.UNKNOWN;
        }
        RefreshToken token = stored.get();
        if (token.getRevokedReason() == null) {
            // active, so the update skipped it for expires_at <= now
            return RotationResult.Reason.EXPIRED;
        }
        if (token.getRevokedReason() != RevokedReason.ROTATED) {
            return RotationResult.Reason.REVOKED;
        }
        int revoked = tokens.revokeActiveInFamily(token.getFamilyId(), RevokedReason.REUSE, now);
        if (revoked > 0) {
            // one alarm per theft (Q24): presenting the same token again finds nothing active and stays silent
            log.warn("refresh token reuse detected userId={} familyId={}", token.getUserId(), token.getFamilyId());
        }
        return RotationResult.Reason.REUSED;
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

    private String store(UUID userId, UUID familyId, Instant now) {
        String raw = generator.newToken();
        tokens.save(RefreshToken.issue(userId, familyId, generator.hash(raw), now.plus(ttl), now));
        return raw;
    }
}
