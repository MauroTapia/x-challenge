package com.xchallenge.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.xchallenge.auth.application.RefreshTokenGenerator;
import com.xchallenge.support.IntegrationTest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.ResultActions;

/** US4: a stolen refresh token stops working (Q1, Q14, Q23, Q24). */
@ExtendWith(OutputCaptureExtension.class)
class AuthRefreshReuseIT extends IntegrationTest {

    private static final String REUSE_WARN = "refresh token reuse detected";

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    RefreshTokenGenerator generator;

    private AuthApi auth;
    private AuthApi.Session ada;

    @BeforeEach
    void registerAda() throws Exception {
        auth = new AuthApi(mockMvc, objectMapper);
        ada = auth.register("ada_reuse");
    }

    @AfterEach
    void deleteUsers() {
        jdbc.update("delete from users where email like ?", "%" + AuthApi.DOMAIN);
    }

    @Test
    void should_revoke_the_whole_family_and_warn_once_when_a_rotated_token_comes_back(CapturedOutput output)
            throws Exception {
        String stolen = ada.refreshToken();
        AuthApi.Session legit = auth.session(auth.refresh(stolen).andReturn()); // A → B

        expectRejected(auth.refresh(stolen)); // A again: reuse

        assertThat(reasonsInFamilyOf(stolen)).containsExactlyInAnyOrder("ROTATED", "REUSE");
        assertThat(reasonOf(legit.refreshToken())).isEqualTo("REUSE");
        expectRejected(auth.refresh(legit.refreshToken())); // B no longer works
        String warns = warnLines(output);
        assertThat(count(warns, REUSE_WARN)).isEqualTo(1);
        assertThat(warns)
                .contains("userId=" + ada.userId())
                .contains("familyId=" + familyOf(stolen))
                .doesNotContain(stolen, legit.refreshToken(), generator.hash(stolen));
    }

    @Test
    void should_warn_once_when_the_same_stolen_token_is_presented_twice(CapturedOutput output) throws Exception {
        String stolen = ada.refreshToken();
        auth.refresh(stolen).andExpect(status().isOk());

        expectRejected(auth.refresh(stolen));
        expectRejected(auth.refresh(stolen));

        assertThat(count(warnLines(output), REUSE_WARN))
                .as("the second presentation revokes nothing new, so it is not a new alarm (Q24)")
                .isEqualTo(1);
    }

    @Test
    void should_reject_a_token_ended_by_logout_silently(CapturedOutput output) throws Exception {
        auth.logout(ada.refreshToken()).andExpect(status().isNoContent());

        expectRejected(auth.refresh(ada.refreshToken()));

        assertThat(reasonsInFamilyOf(ada.refreshToken())).containsExactly("LOGOUT");
        assertThat(warnLines(output)).doesNotContain(REUSE_WARN);
    }

    @Test
    void should_reject_a_token_of_a_family_already_revoked_for_reuse_silently(CapturedOutput output) throws Exception {
        String stolen = ada.refreshToken();
        AuthApi.Session legit = auth.session(auth.refresh(stolen).andReturn());
        expectRejected(auth.refresh(stolen)); // first and only WARN

        expectRejected(auth.refresh(legit.refreshToken())); // B is REUSE now: silent

        assertThat(count(warnLines(output), REUSE_WARN)).isEqualTo(1);
    }

    @Test
    void should_let_exactly_one_of_two_concurrent_refreshes_with_the_same_token_succeed() throws Exception {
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

    private void expectRejected(ResultActions result) throws Exception {
        result.andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("refresh_token=;")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")))
                .andExpect(contract.matches());
    }

    private static String warnLines(CapturedOutput output) {
        return output.getAll().lines().filter(line -> line.contains(" WARN ")).reduce("", (a, b) -> a + b + "\n");
    }

    private static int count(String text, String needle) {
        return (int)
                Pattern.compile(Pattern.quote(needle)).matcher(text).results().count();
    }

    private Map<String, Object> row(String raw) {
        return jdbc.queryForMap("select * from refresh_tokens where token_hash = ?", generator.hash(raw));
    }

    private Object familyOf(String raw) {
        return row(raw).get("family_id");
    }

    private String reasonOf(String raw) {
        return (String) row(raw).get("revoked_reason");
    }

    private List<String> reasonsInFamilyOf(String raw) {
        return jdbc.queryForList(
                "select revoked_reason from refresh_tokens where family_id = ?", String.class, familyOf(raw));
    }
}
