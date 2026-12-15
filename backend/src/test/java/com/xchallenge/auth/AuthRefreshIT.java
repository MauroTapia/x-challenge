package com.xchallenge.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.xchallenge.auth.application.RefreshTokenGenerator;
import com.xchallenge.auth.infrastructure.security.JwtService;
import com.xchallenge.support.IntegrationTest;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MvcResult;

/** US3: silent renewal (research R5; data-model.md "Presenting a token"; Q9, Q14). */
class AuthRefreshIT extends IntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    JwtService jwtService;

    @Autowired
    RefreshTokenGenerator generator;

    private AuthApi auth;
    private AuthApi.Session ada;

    @BeforeEach
    void registerAda() throws Exception {
        auth = new AuthApi(mockMvc, objectMapper);
        ada = auth.register("ada_refresh");
    }

    @AfterEach
    void deleteUsers() {
        jdbc.update("delete from users where email like ?", "%" + AuthApi.DOMAIN);
    }

    @Test
    void should_rotate_a_valid_token_within_its_family_and_slide_the_expiry() throws Exception {
        MvcResult result = auth.refresh(ada.refreshToken())
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("refresh_token=")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=604800")))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.user.id").value(ada.userId().toString()))
                .andExpect(jsonPath("$.user.username").value("ada_refresh"))
                .andExpect(contract.matches())
                .andReturn();
        AuthApi.Session renewed = auth.session(result);

        assertThat(renewed.refreshToken()).isNotEqualTo(ada.refreshToken());
        assertThat(jwtService.verify(renewed.accessToken())).contains(ada.userId());
        Map<String, Object> old = row(ada.refreshToken());
        Map<String, Object> successor = row(renewed.refreshToken());
        assertThat(old.get("revoked_reason")).isEqualTo("ROTATED");
        assertThat(successor.get("revoked_reason")).isNull();
        assertThat(successor.get("family_id")).isEqualTo(old.get("family_id"));
        Instant created = ((Timestamp) successor.get("created_at")).toInstant();
        Instant expires = ((Timestamp) successor.get("expires_at")).toInstant();
        assertThat(Duration.between(created, expires)).isEqualTo(Duration.ofDays(7)); // sliding (Q9)
        assertThat(((Timestamp) old.get("revoked_at")).toInstant()).isEqualTo(created);
    }

    @Test
    void should_keep_rotating_with_each_new_token() throws Exception {
        AuthApi.Session second = auth.session(auth.refresh(ada.refreshToken()).andReturn());
        AuthApi.Session third = auth.session(auth.refresh(second.refreshToken()).andReturn());

        assertThat(row(third.refreshToken()).get("revoked_reason")).isNull();
        assertThat(row(second.refreshToken()).get("revoked_reason")).isEqualTo("ROTATED");
    }

    @Test
    void should_reject_a_missing_cookie() throws Exception {
        expectRejected(auth.refresh(null).andReturn());
    }

    @Test
    void should_reject_an_unknown_token() throws Exception {
        expectRejected(auth.refresh(generator.newToken()).andReturn());
    }

    @Test
    void should_reject_an_expired_token_without_rotating_it() throws Exception {
        String expired = insertToken(Instant.now().minus(1, ChronoUnit.MINUTES));

        expectRejected(auth.refresh(expired).andReturn());

        assertThat(row(expired).get("revoked_at")).isNull();
        assertThat(row(expired).get("revoked_reason")).isNull();
    }

    @Test
    void should_reject_a_token_revoked_by_logout() throws Exception {
        auth.logout(ada.refreshToken());

        expectRejected(auth.refresh(ada.refreshToken()).andReturn());
    }

    @Test
    void should_rotate_only_once_when_the_same_token_arrives_twice_at_the_same_time() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<MockHttpServletResponse>> calls = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                calls.add(pool.submit(refreshAfter(start, ada.refreshToken())));
            }
            start.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (Future<MockHttpServletResponse> call : calls) {
                statuses.add(call.get().getStatus());
            }

            assertThat(statuses).containsExactlyInAnyOrder(200, 401);
            assertThat(jdbc.queryForObject(
                            "select count(*) from refresh_tokens where family_id = ? and revoked_reason = 'ROTATED'",
                            Long.class,
                            row(ada.refreshToken()).get("family_id")))
                    .as("the original token was rotated exactly once")
                    .isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    private Callable<MockHttpServletResponse> refreshAfter(CountDownLatch start, String token) {
        return () -> {
            start.await();
            return auth.refresh(token).andReturn().getResponse();
        };
    }

    private void expectRejected(MvcResult result) throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(401);
        assertThat(result.getResponse().getContentType()).isEqualTo("application/problem+json");
        assertThat(objectMapper
                        .readTree(result.getResponse().getContentAsString())
                        .at("/requestId")
                        .asText())
                .isNotBlank();
        assertThat(result.getResponse().getHeader(HttpHeaders.SET_COOKIE))
                .as("a refused refresh token is cleared (Q24)")
                .contains("refresh_token=;")
                .contains("Max-Age=0")
                .contains("Path=/api/v1/auth");
        contract.assertMatches(result);
    }

    /** A token for Ada in a new family, stored as the app stores them; returns the raw value. */
    private String insertToken(Instant expiresAt) {
        String raw = generator.newToken();
        jdbc.update(
                "insert into refresh_tokens (user_id, family_id, token_hash, expires_at) values (?, ?, ?, ?)",
                ada.userId(),
                UUID.randomUUID(),
                generator.hash(raw),
                Timestamp.from(expiresAt));
        return raw;
    }

    private Map<String, Object> row(String raw) {
        return jdbc.queryForMap("select * from refresh_tokens where token_hash = ?", generator.hash(raw));
    }
}
