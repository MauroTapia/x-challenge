package com.xchallenge.auth.infrastructure.security;

import static org.hamcrest.Matchers.containsStringIgnoringCase;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.xchallenge.support.IntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

/** Public allowlist and CORS of SecurityConfig (research R7). */
class SecurityConfigIT extends IntegrationTest {

    private static final String SPA = "http://localhost:5173";

    @Test
    void should_let_anonymous_visitors_read_a_single_tweet() throws Exception {
        // No tweets controller yet (lane 003): security lets the request through and MVC answers 404.
        mockMvc.perform(get("/api/v1/tweets/{id}", UUID.randomUUID())).andExpect(status().isNotFound());
    }

    @Test
    void should_keep_other_tweet_routes_protected() throws Exception {
        mockMvc.perform(post("/api/v1/tweets")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/tweets/{id}/replies", UUID.randomUUID())).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/tweets/{id}/like", UUID.randomUUID())).andExpect(status().isUnauthorized());
    }

    @Test
    void should_let_the_spa_send_x_request_id_in_a_preflight() throws Exception {
        mockMvc.perform(options("/api/v1/auth/login")
                        .header(HttpHeaders.ORIGIN, SPA)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "content-type, x-request-id"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, SPA))
                .andExpect(header().string(
                                HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS, containsStringIgnoringCase("x-request-id")))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));
    }

    @Test
    void should_expose_x_request_id_and_location_to_the_spa() throws Exception {
        mockMvc.perform(post("/api/v1/auth/logout").header(HttpHeaders.ORIGIN, SPA))
                .andExpect(header().string(
                                HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, containsStringIgnoringCase("X-Request-Id")))
                .andExpect(header().string(
                                HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, containsStringIgnoringCase("Location")));
    }
}
