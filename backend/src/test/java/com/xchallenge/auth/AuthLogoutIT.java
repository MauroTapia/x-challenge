package com.xchallenge.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.xchallenge.support.IntegrationTest;
import jakarta.servlet.http.Cookie;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

/** US2: sign out (spec.md scenarios 3–5; Q2, XII.5). */
class AuthLogoutIT extends IntegrationTest {

    // An HS256 token signed with another key: what an expired or stale bearer looks like to the server.
    private static final String STALE_BEARER = "Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJ4In0.c2lnbmF0dXJl";

    @Autowired
    JdbcTemplate jdbc;

    private AuthApi auth;
    private AuthApi.Session ada;

    @BeforeEach
    void registerAda() throws Exception {
        auth = new AuthApi(mockMvc, objectMapper);
        ada = auth.register("ada_logout");
    }

    @AfterEach
    void deleteUsers() {
        jdbc.update("delete from users where email like ?", "%" + AuthApi.DOMAIN);
    }

    @Test
    void should_answer_204_with_an_empty_body_and_clear_the_cookie() throws Exception {
        expectLoggedOut(auth.logout(ada.refreshToken()));

        assertThat(reasonsOf(ada.refreshToken())).containsExactly("LOGOUT");
        auth.refresh(ada.refreshToken()).andExpect(status().isUnauthorized()).andExpect(contract.matches());
    }

    @Test
    void should_answer_204_again_when_called_twice() throws Exception {
        expectLoggedOut(auth.logout(ada.refreshToken()));
        expectLoggedOut(auth.logout(ada.refreshToken()));

        assertThat(reasonsOf(ada.refreshToken())).containsExactly("LOGOUT");
    }

    @Test
    void should_answer_204_without_a_cookie() throws Exception {
        expectLoggedOut(auth.logout(null));
    }

    @Test
    void should_answer_204_for_an_unknown_cookie() throws Exception {
        expectLoggedOut(auth.logout("not-a-token-we-issued"));
    }

    @Test
    void should_answer_204_with_a_stale_bearer_and_no_bearer() throws Exception {
        expectLoggedOut(mockMvc.perform(post("/api/v1/auth/logout")
                .header(HttpHeaders.AUTHORIZATION, STALE_BEARER)
                .cookie(new Cookie("refresh_token", ada.refreshToken()))));

        assertThat(reasonsOf(ada.refreshToken())).containsExactly("LOGOUT");
    }

    @Test
    void should_end_only_the_session_of_this_device() throws Exception {
        AuthApi.Session otherDevice = auth.session(
                auth.login("ada_logout" + AuthApi.DOMAIN, AuthApi.PASSWORD).andReturn());

        expectLoggedOut(auth.logout(ada.refreshToken()));

        assertThat(reasonsOf(ada.refreshToken())).containsExactly("LOGOUT");
        assertThat(reasonsOf(otherDevice.refreshToken())).containsOnlyNulls();
        auth.refresh(ada.refreshToken()).andExpect(status().isUnauthorized());
        auth.refresh(otherDevice.refreshToken()).andExpect(status().isOk()).andExpect(contract.matches());
    }

    private void expectLoggedOut(ResultActions result) throws Exception {
        result.andExpect(status().isNoContent())
                .andExpect(content().string(""))
                .andExpect(header().exists("X-Request-Id"))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("refresh_token=;")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Path=/api/v1/auth")))
                .andExpect(contract.matches());
    }

    /** revoked_reason of every token in the family of {@code refreshToken}. */
    private List<String> reasonsOf(String refreshToken) {
        return jdbc.queryForList(
                "select t.revoked_reason from refresh_tokens t join refresh_tokens s on s.family_id = t.family_id"
                        + " where s.token_hash = encode(sha256(convert_to(?, 'UTF8')), 'hex')",
                String.class,
                refreshToken);
    }
}
