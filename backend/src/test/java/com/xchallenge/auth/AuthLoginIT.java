package com.xchallenge.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.xchallenge.auth.infrastructure.security.JwtService;
import com.xchallenge.support.IntegrationTest;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;

/** US2: sign in (spec.md scenarios 1–2). */
class AuthLoginIT extends IntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    JwtService jwtService;

    private AuthApi auth;
    private AuthApi.Session ada;

    @BeforeEach
    void registerAda() throws Exception {
        auth = new AuthApi(mockMvc, objectMapper);
        ada = auth.register("ada_login");
    }

    @AfterEach
    void deleteUsers() {
        jdbc.update("delete from users where email like ?", "%" + AuthApi.DOMAIN);
    }

    @Test
    void should_sign_in_with_the_email_in_any_case_and_with_surrounding_spaces() throws Exception {
        MvcResult result = auth.login("  ADA_LOGIN" + AuthApi.DOMAIN.toUpperCase() + " ", AuthApi.PASSWORD)
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("refresh_token=")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("HttpOnly")))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.user.id").value(ada.userId().toString()))
                .andExpect(jsonPath("$.user.username").value("ada_login"))
                .andExpect(contract.matches())
                .andReturn();

        AuthApi.Session session = auth.session(result);
        assertThat(jwtService.verify(session.accessToken())).contains(ada.userId());
        assertThat(session.refreshToken()).isNotEqualTo(ada.refreshToken());
    }

    @Test
    void should_open_a_new_session_family_on_every_login() throws Exception {
        auth.session(auth.login("ada_login" + AuthApi.DOMAIN, AuthApi.PASSWORD).andReturn());

        assertThat(jdbc.queryForObject(
                        "select count(distinct family_id) from refresh_tokens where user_id = ?",
                        Long.class,
                        ada.userId()))
                .isEqualTo(2);
    }

    @Test
    void should_answer_unknown_email_and_wrong_password_identically() throws Exception {
        MvcResult unknown = auth.login("nobody" + AuthApi.DOMAIN, AuthApi.PASSWORD)
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Invalid email or password"))
                .andExpect(contract.matches())
                .andReturn();
        MvcResult wrongPassword = auth.login("ada_login" + AuthApi.DOMAIN, "wrong password")
                .andExpect(status().isUnauthorized())
                .andExpect(contract.matches())
                .andReturn();

        assertThat(withoutRequestId(wrongPassword)).isEqualTo(withoutRequestId(unknown));
        assertThat(wrongPassword.getResponse().getHeader(HttpHeaders.SET_COOKIE))
                .isNull();
        assertThat(unknown.getResponse().getHeader(HttpHeaders.SET_COOKIE)).isNull();
    }

    @Test
    void should_sign_in_although_a_stale_bearer_is_sent() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer expired.or.garbage")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("email", "ada_login" + AuthApi.DOMAIN, "password", AuthApi.PASSWORD))))
                .andExpect(status().isOk());
    }

    @Test
    void should_reject_a_login_without_password_as_a_validation_error() throws Exception {
        // the request breaks the contract on purpose: validate only the response
        auth.login("ada_login" + AuthApi.DOMAIN, "")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("password"))
                .andExpect(contract.responseMatches());
    }

    private ObjectNode withoutRequestId(MvcResult result) throws Exception {
        ObjectNode body =
                (ObjectNode) objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(body.has("requestId")).isTrue();
        body.remove("requestId");
        return body;
    }
}
