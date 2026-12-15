package com.xchallenge.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.xchallenge.support.IntegrationTest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * Rule XI.5 (research R11, Q12, Q21): no secret reaches the logs, even at DEBUG. At INFO this test would pass
 * without proving anything, so Spring Web, Spring Security and our own code log at DEBUG here.
 */
@ExtendWith(OutputCaptureExtension.class)
@TestPropertySource(
        properties = {
            "logging.level.org.springframework.web=DEBUG",
            "logging.level.org.springframework.security=DEBUG",
            "logging.level.com.xchallenge=DEBUG"
        })
class AuthLoggingIT extends IntegrationTest {

    private static final String EMAIL_AS_TYPED = "Zz.Secret.Mail" + AuthApi.DOMAIN.toUpperCase();
    private static final String EMAIL = EMAIL_AS_TYPED.toLowerCase();
    private static final String PASSWORD = "Unmistakable-Pa55phrase!";

    @Autowired
    JdbcTemplate jdbc;

    @AfterEach
    void deleteUsers() {
        jdbc.update("delete from users where email like ?", "%" + AuthApi.DOMAIN);
    }

    @Test
    void should_log_no_password_email_or_token_through_register_login_refresh_and_logout(CapturedOutput output)
            throws Exception {
        AuthApi auth = new AuthApi(mockMvc, objectMapper);
        List<String> secrets = new ArrayList<>(List.of(PASSWORD, EMAIL_AS_TYPED, EMAIL));

        AuthApi.Session registered = auth.session(mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email",
                                EMAIL_AS_TYPED,
                                "password",
                                PASSWORD,
                                "username",
                                "zz_logs",
                                "displayName",
                                "Logs"))))
                .andReturn());
        auth.login(EMAIL, "wrong " + PASSWORD).andExpect(status().isUnauthorized());
        AuthApi.Session loggedIn =
                auth.session(auth.login(EMAIL_AS_TYPED, PASSWORD).andReturn());
        AuthApi.Session refreshed =
                auth.session(auth.refresh(loggedIn.refreshToken()).andReturn());
        auth.refresh(loggedIn.refreshToken()).andExpect(status().isUnauthorized()); // reuse: logs a WARN
        mockMvc.perform(get("/api/v1/timeline").header(HttpHeaders.AUTHORIZATION, "Bearer " + refreshed.accessToken()));
        auth.logout(registered.refreshToken()).andExpect(status().isNoContent());

        for (AuthApi.Session session : List.of(registered, loggedIn, refreshed)) {
            secrets.add(session.accessToken());
            secrets.add(session.refreshToken());
        }

        String logs = output.getAll();
        assertThat(logs).as("DEBUG really was on").contains(" DEBUG ");
        assertThat(logs).as("business events are logged").contains("user registered userId=", "reuse detected");
        for (String secret : secrets) {
            assertThat(logs).as("a secret of length %d leaked", secret.length()).doesNotContain(secret);
        }
        assertThat(logs).doesNotContain("Bearer ey").doesNotContain("refresh_token=");
    }
}
