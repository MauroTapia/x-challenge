package com.xchallenge.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.xchallenge.auth.infrastructure.security.JwtService;
import com.xchallenge.support.IntegrationTest;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

/** US1: create an account and start using the app (spec.md acceptance scenarios 1–6). */
class AuthRegisterIT extends IntegrationTest {

    static final String DOMAIN = "@register.test";

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    JwtService jwtService;

    @AfterEach
    void deleteUsers() {
        jdbc.update("delete from users where email like ?", "%" + DOMAIN); // cascades to refresh_tokens
    }

    @Test
    void should_create_the_account_and_sign_the_visitor_in() throws Exception {
        var result = register("ada" + DOMAIN, "correct horse", "Ada_L", "Ada Lovelace")
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, "/api/v1/users/Ada_L"))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("refresh_token=")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("HttpOnly")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("SameSite=Strict")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Path=/api/v1/auth")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=604800")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Secure")))
                .andExpect(header().exists("X-Request-Id"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andExpect(jsonPath("$.user.username").value("Ada_L"))
                .andExpect(jsonPath("$.user.displayName").value("Ada Lovelace"))
                .andExpect(jsonPath("$.user.id", matchesPattern("[0-9a-f-]{36}")))
                .andExpect(jsonPath("$.user.email").doesNotExist())
                .andExpect(contract.matches())
                .andReturn();

        var body = objectMapper.readTree(result.getResponse().getContentAsString());
        UUID userId = UUID.fromString(body.at("/user/id").asText());
        assertThat(jwtService.verify(body.at("/accessToken").asText())).contains(userId);
        String cookie = result.getResponse().getCookie("refresh_token").getValue();
        assertThat(cookie).matches("^[A-Za-z0-9_-]{43}$");
        assertThat(jdbc.queryForObject(
                        "select count(*) from refresh_tokens where user_id = ? and revoked_at is null"
                                + " and token_hash <> ? and family_id is not null",
                        Long.class,
                        userId,
                        cookie))
                .as("one active token stored, hashed, never the raw value")
                .isEqualTo(1);
    }

    @Test
    void should_store_the_email_trimmed_and_lowercased_and_the_display_name_trimmed() throws Exception {
        register("  Grace" + DOMAIN.toUpperCase() + " ", "correct horse", "grace", "  Grace Hopper  ")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.displayName").value("Grace Hopper"))
                .andExpect(contract.matches());

        assertThat(jdbc.queryForObject("select email from users where username = 'grace'", String.class))
                .isEqualTo("grace" + DOMAIN);
    }

    @Test
    void should_reject_an_email_taken_with_other_case_and_spaces() throws Exception {
        register("Ada" + DOMAIN.toUpperCase(), "correct horse", "Ada_L", "Ada").andExpect(status().isCreated());

        register(" ada" + DOMAIN + " ", "correct horse", "someone_else", "Someone")
                .andExpect(status().isConflict())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors[0].field").value("email"))
                .andExpect(jsonPath("$.errors[0].message").value("already taken"))
                .andExpect(jsonPath("$.requestId").exists())
                .andExpect(contract.matches());
    }

    @Test
    void should_reject_a_username_taken_with_other_case_and_keep_the_original() throws Exception {
        register("ada" + DOMAIN, "correct horse", "Ada_L", "Ada").andExpect(status().isCreated());

        register("other" + DOMAIN, "correct horse", "ada_l", "Other")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors[0].field").value("username"))
                .andExpect(contract.matches());

        assertThat(jdbc.queryForList("select username from users where email like ?", String.class, "%" + DOMAIN))
                .containsExactly("Ada_L");
    }

    @Test
    void should_report_both_fields_when_both_are_taken() throws Exception {
        register("ada" + DOMAIN, "correct horse", "Ada_L", "Ada").andExpect(status().isCreated());

        register("ada" + DOMAIN, "correct horse", "ADA_L", "Ada again")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Email or username already taken"))
                .andExpect(jsonPath("$.errors[0].field").value("email"))
                .andExpect(jsonPath("$.errors[1].field").value("username"))
                .andExpect(contract.matches());
    }

    @Test
    void should_reject_a_password_over_72_bytes_even_if_under_72_characters() throws Exception {
        String password = "€".repeat(30); // 30 characters, 90 bytes (spec.md US1 scenario 5)

        register("ada" + DOMAIN, password, "Ada_L", "Ada")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("password"))
                .andExpect(contract.matches());
    }

    @Test
    void should_reject_a_blank_display_name() throws Exception {
        register("ada" + DOMAIN, "correct horse", "Ada_L", "    ")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("displayName"))
                .andExpect(contract.matches());
    }

    @Test
    void should_reject_a_short_password_and_a_malformed_username_and_email() throws Exception {
        register("not-an-email", "short", "a!", "Ada")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field")
                        .value(org.hamcrest.Matchers.containsInAnyOrder("email", "password", "username")))
                // the request breaks the contract on purpose: validate only the response
                .andExpect(contract.responseMatches());
    }

    @Test
    void should_ignore_a_stale_bearer_on_register() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer not-a-valid-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("ada" + DOMAIN, "correct horse", "Ada_L", "Ada")))
                .andExpect(status().isCreated());
    }

    ResultActions register(String email, String password, String username, String displayName) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(email, password, username, displayName)));
    }

    private String json(String email, String password, String username, String displayName) throws Exception {
        return objectMapper.writeValueAsString(
                Map.of("email", email, "password", password, "username", username, "displayName", displayName));
    }
}
