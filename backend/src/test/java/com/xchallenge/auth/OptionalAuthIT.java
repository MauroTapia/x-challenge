package com.xchallenge.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.xchallenge.auth.application.AuthProperties;
import com.xchallenge.auth.infrastructure.security.JwtService;
import com.xchallenge.shared.web.Viewer;
import com.xchallenge.support.IntegrationTest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** US5: public routes know who is looking (Q3, Q4). */
@Import(OptionalAuthIT.ViewerEchoController.class)
class OptionalAuthIT extends IntegrationTest {

    private static final String PUBLIC_USER = "/api/v1/users/{username}";
    private static final String ECHO = "/api/v1/users/_viewer-echo";

    /** Test-only endpoint, not in the contract: shows which Viewer a controller receives. */
    @TestComponent
    @RestController
    static class ViewerEchoController {

        @GetMapping(ECHO)
        Map<String, Object> echo(Viewer viewer) {
            return Map.of(
                    "anonymous", viewer.isAnonymous(),
                    "userId", viewer.userId().map(UUID::toString).orElse(""));
        }
    }

    @Autowired
    JwtService jwtService;

    @Autowired
    AuthProperties properties;

    @Test
    void should_serve_a_public_route_to_an_anonymous_viewer() throws Exception {
        mockMvc.perform(get(PUBLIC_USER, "nobody_here"))
                .andExpect(status().isNotFound()) // no users controller yet (lane 002); security let it through
                .andExpect(contract.matches());
        mockMvc.perform(get(ECHO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.anonymous").value(true))
                .andExpect(jsonPath("$.userId").value(""));
    }

    @Test
    void should_serve_a_public_route_to_the_user_of_a_valid_bearer() throws Exception {
        UUID user = UUID.randomUUID();
        String bearer = "Bearer " + jwtService.issue(user).value();

        mockMvc.perform(get(PUBLIC_USER, "nobody_here").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isNotFound())
                .andExpect(contract.matches());
        mockMvc.perform(get(ECHO).header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.anonymous").value(false))
                .andExpect(jsonPath("$.userId").value(user.toString()));
    }

    @Test
    void should_reject_an_expired_bearer_on_a_public_route() throws Exception {
        Clock anHourAgo = Clock.fixed(Instant.now(Clock.systemUTC()).minus(Duration.ofHours(1)), ZoneOffset.UTC);
        String expired =
                new JwtService(properties, anHourAgo).issue(UUID.randomUUID()).value();

        mockMvc.perform(get(PUBLIC_USER, "nobody_here").header(HttpHeaders.AUTHORIZATION, "Bearer " + expired))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists("X-Request-Id"))
                .andExpect(jsonPath("$.requestId").exists())
                .andExpect(contract.matches());
    }

    @Test
    void should_reject_a_malformed_bearer_on_a_public_route() throws Exception {
        mockMvc.perform(get(PUBLIC_USER, "nobody_here").header(HttpHeaders.AUTHORIZATION, "Bearer garbage"))
                .andExpect(status().isUnauthorized())
                .andExpect(contract.matches());
    }

    @Test
    void should_let_a_valid_bearer_through_a_protected_route() throws Exception {
        String bearer = "Bearer " + jwtService.issue(UUID.randomUUID()).value();

        // no timeline controller yet (lane 005): passing security means 404 instead of 401
        mockMvc.perform(get("/api/v1/timeline").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isNotFound());
    }
}
