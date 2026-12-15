package com.xchallenge.auth.infrastructure.security;

import com.xchallenge.auth.application.AuthProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Issues and verifies the 15-minute HS256 access token (research R3). Claims: {@code sub} (user id), {@code iat},
 * {@code exp}, {@code iss=x-challenge}. Verification allows 30 s of clock skew and accepts only HS256, whatever
 * other HMAC algorithm the key would allow. Time comes from the injected {@link Clock} (X.4).
 */
@Component
public class JwtService {

    static final String ISSUER = "x-challenge";
    static final long CLOCK_SKEW_SECONDS = 30;

    private static final Logger log = LoggerFactory.getLogger(JwtService.class);
    private static final String ALGORITHM = Jwts.SIG.HS256.getId();

    private final SecretKey key;
    private final Duration ttl;
    private final Clock clock;
    private final JwtParser parser;

    public JwtService(AuthProperties properties, Clock clock) {
        this.key = Keys.hmacShaKeyFor(properties.jwtSecret().getBytes(StandardCharsets.UTF_8));
        this.ttl = properties.accessTokenTtl();
        this.clock = clock;
        this.parser = Jwts.parser()
                .verifyWith(key)
                .requireIssuer(ISSUER)
                .clockSkewSeconds(CLOCK_SKEW_SECONDS)
                .clock(() -> Date.from(clock.instant()))
                .build();
    }

    public AccessToken issue(UUID userId) {
        Instant now = clock.instant();
        String token = Jwts.builder()
                .subject(userId.toString())
                .issuer(ISSUER)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(ttl)))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
        return new AccessToken(token, ttl.toSeconds());
    }

    /**
     * The user id of a valid token, or empty if the token is malformed, unsigned, signed with another key or
     * algorithm, from another issuer, expired beyond the skew, or has no subject or one that is not a UUID. The
     * reason is logged at DEBUG by exception type only, never with the token or its claims.
     */
    public Optional<UUID> verify(String token) {
        try {
            Jws<Claims> jws = parser.parseSignedClaims(token);
            if (!ALGORITHM.equals(jws.getHeader().getAlgorithm())) {
                log.debug("access token rejected: algorithm {}", jws.getHeader().getAlgorithm());
                return Optional.empty();
            }
            String subject = jws.getPayload().getSubject();
            if (subject == null) {
                log.debug("access token rejected: no subject");
                return Optional.empty();
            }
            return Optional.of(UUID.fromString(subject));
        } catch (JwtException | IllegalArgumentException e) {
            log.debug("access token rejected: {}", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }
}
