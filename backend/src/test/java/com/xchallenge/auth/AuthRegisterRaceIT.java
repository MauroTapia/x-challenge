package com.xchallenge.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.xchallenge.support.IntegrationTest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;

/** US1 scenario 7 (Q22): two registrations with the same email at the same time. */
class AuthRegisterRaceIT extends IntegrationTest {

    private static final String EMAIL = "race" + AuthRegisterIT.DOMAIN;

    @Autowired
    JdbcTemplate jdbc;

    @AfterEach
    void deleteUsers() {
        jdbc.update("delete from users where email like ?", "%" + AuthRegisterIT.DOMAIN);
    }

    @Test
    void should_create_exactly_one_account_and_answer_the_other_with_the_same_conflict() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<MockHttpServletResponse>> calls = new ArrayList<>();
            for (String username : List.of("racer_one", "racer_two")) {
                calls.add(pool.submit(registerAfter(start, username)));
            }
            start.countDown();

            List<MockHttpServletResponse> responses = new ArrayList<>();
            for (Future<MockHttpServletResponse> call : calls) {
                responses.add(call.get());
            }

            assertThat(responses).extracting(MockHttpServletResponse::getStatus).containsExactlyInAnyOrder(201, 409);
            MockHttpServletResponse conflict = responses.stream()
                    .filter(r -> r.getStatus() == 409)
                    .findFirst()
                    .orElseThrow();
            var body = objectMapper.readTree(conflict.getContentAsString());
            assertThat(body.at("/detail").asText()).isEqualTo("Email or username already taken");
            assertThat(body.at("/errors/0/field").asText()).isEqualTo("email");
            assertThat(body.at("/errors/0/message").asText()).isEqualTo("already taken");
            assertThat(body.at("/errors").size()).isEqualTo(1);
            assertThat(jdbc.queryForObject("select count(*) from users where email = ?", Long.class, EMAIL))
                    .isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    private Callable<MockHttpServletResponse> registerAfter(CountDownLatch start, String username) {
        return () -> {
            start.await();
            return mockMvc.perform(post("/api/v1/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "email",
                                    EMAIL,
                                    "password",
                                    "correct horse",
                                    "username",
                                    username,
                                    "displayName",
                                    "Racer"))))
                    .andReturn()
                    .getResponse();
        };
    }
}
