package com.xchallenge.auth.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.xchallenge.auth.application.AuthProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

    private static final String SECRET = "test-secret-test-secret-test-secret-test-secret-0123"; // 51 bytes
    private static final SecretKey KEY = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
    private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");
    private static final Duration TTL = Duration.ofMinutes(15);
    private static final UUID USER = UUID.fromString("5b0c3a8e-2f4d-4e1a-9c77-1d2e3f4a5b6c");

    private final JwtService issuer = serviceAt(NOW);

    @Test
    void should_issue_a_token_that_verifies_to_its_user() {
        AccessToken token = issuer.issue(USER);

        assertThat(token.expiresInSeconds()).isEqualTo(900);
        assertThat(serviceAt(NOW.plusSeconds(60)).verify(token.value())).contains(USER);
    }

    @Test
    void should_put_sub_iat_exp_and_iss_in_the_token() {
        Claims claims = Jwts.parser()
                .verifyWith(KEY)
                .clock(() -> Date.from(NOW))
                .build()
                .parseSignedClaims(issuer.issue(USER).value())
                .getPayload();

        assertThat(claims.getSubject()).isEqualTo(USER.toString());
        assertThat(claims.getIssuer()).isEqualTo("x-challenge");
        assertThat(claims.getIssuedAt().toInstant()).isEqualTo(NOW);
        assertThat(claims.getExpiration().toInstant()).isEqualTo(NOW.plus(TTL));
    }

    @Test
    void should_accept_a_token_up_to_30_seconds_after_it_expires() {
        String token = issuer.issue(USER).value();

        assertThat(serviceAt(NOW.plus(TTL).plusSeconds(30)).verify(token)).contains(USER);
    }

    @Test
    void should_reject_a_token_31_seconds_after_it_expires() {
        String token = issuer.issue(USER).value();

        assertThat(serviceAt(NOW.plus(TTL).plusSeconds(31)).verify(token)).isEmpty();
    }

    @Test
    void should_reject_a_token_from_another_issuer() {
        String token = validClaims()
                .issuer("someone-else")
                .signWith(KEY, Jwts.SIG.HS256)
                .compact();

        assertThat(issuer.verify(token)).isEmpty();
    }

    @Test
    void should_reject_a_token_signed_with_another_key() {
        SecretKey otherKey =
                Keys.hmacShaKeyFor("another-secret-another-secret-another-secret!!".getBytes(StandardCharsets.UTF_8));
        String token = validClaims().signWith(otherKey, Jwts.SIG.HS256).compact();

        assertThat(issuer.verify(token)).isEmpty();
    }

    @Test
    void should_reject_a_token_signed_with_another_hmac_algorithm() {
        String token = validClaims().signWith(KEY, Jwts.SIG.HS384).compact();

        assertThat(issuer.verify(token)).isEmpty();
    }

    @Test
    void should_reject_an_unsigned_token() {
        String token = validClaims().compact();

        assertThat(issuer.verify(token)).isEmpty();
    }

    @Test
    void should_reject_a_token_whose_payload_was_changed() {
        String[] parts = issuer.issue(USER).value().split("\\.");
        String otherPayload = issuer.issue(UUID.randomUUID()).value().split("\\.")[1];

        assertThat(issuer.verify(parts[0] + "." + otherPayload + "." + parts[2]))
                .isEmpty();
    }

    @Test
    void should_reject_a_subject_that_is_not_a_uuid() {
        String token =
                validClaims().subject("admin").signWith(KEY, Jwts.SIG.HS256).compact();

        assertThat(issuer.verify(token)).isEmpty();
    }

    @Test
    void should_reject_a_token_without_subject() {
        String token = Jwts.builder()
                .issuer("x-challenge")
                .issuedAt(Date.from(NOW))
                .expiration(Date.from(NOW.plus(TTL)))
                .signWith(KEY, Jwts.SIG.HS256)
                .compact();

        assertThat(issuer.verify(token)).isEmpty();
    }

    @Test
    void should_reject_malformed_tokens() {
        assertThat(issuer.verify("not-a-jwt")).isEmpty();
        assertThat(issuer.verify("a.b.c")).isEmpty();
        assertThat(issuer.verify("")).isEmpty();
    }

    private static io.jsonwebtoken.JwtBuilder validClaims() {
        return Jwts.builder()
                .subject(USER.toString())
                .issuer("x-challenge")
                .issuedAt(Date.from(NOW))
                .expiration(Date.from(NOW.plus(TTL)));
    }

    private static JwtService serviceAt(Instant instant) {
        return new JwtService(
                new AuthProperties(SECRET, TTL, Duration.ofDays(7), true), Clock.fixed(instant, ZoneOffset.UTC));
    }
}
