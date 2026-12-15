package com.xchallenge.auth.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xchallenge.auth.application.AuthProperties;
import com.xchallenge.shared.web.RequestId;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.MDC;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** research R6: every request is anonymous, a user, or rejected. */
class JwtAuthenticationFilterTest {

    private static final AuthProperties PROPERTIES =
            new AuthProperties("0123456789abcdef0123456789abcdef", Duration.ofMinutes(15), Duration.ofDays(7), true);
    private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");
    private static final UUID USER = UUID.randomUUID();

    private final ObjectMapper objectMapper = Jackson2ObjectMapperBuilder.json().build();
    private final JwtService jwt = new JwtService(PROPERTIES, Clock.fixed(NOW, ZoneOffset.UTC));
    private final JwtAuthenticationFilter filter =
            new JwtAuthenticationFilter(jwt, new ProblemSecurityHandlers(objectMapper));

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        MDC.remove(RequestId.MDC_KEY);
    }

    @Test
    void should_let_a_request_without_authorization_through_anonymous() throws Exception {
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(get("/api/v1/users/ada"), new MockHttpServletResponse(), chain);

        assertThat(chain.getRequest()).isNotNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void should_authenticate_a_valid_bearer_as_its_user() throws Exception {
        MockHttpServletRequest request = get("/api/v1/users/ada");
        request.addHeader("Authorization", "Bearer " + jwt.issue(USER).value());
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, new MockHttpServletResponse(), chain);

        assertThat(chain.getRequest()).isNotNull();
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertThat(authentication).isNotNull();
        assertThat(authentication.isAuthenticated()).isTrue();
        assertThat(authentication.getPrincipal()).isEqualTo(new UserPrincipal(USER));
    }

    @Test
    void should_accept_the_scheme_in_any_case() throws Exception {
        MockHttpServletRequest request = get("/api/v1/users/ada");
        request.addHeader("Authorization", "bearer " + jwt.issue(USER).value());

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
    }

    @Test
    void should_reject_an_expired_bearer_with_a_401_problem_carrying_the_request_id() throws Exception {
        String expired = new JwtService(PROPERTIES, Clock.fixed(NOW.minus(Duration.ofHours(1)), ZoneOffset.UTC))
                .issue(USER)
                .value();
        MDC.put(RequestId.MDC_KEY, "filter-test-0001");

        MockHttpServletResponse response = rejected("Bearer " + expired);

        JsonNode problem = objectMapper.readTree(response.getContentAsString());
        assertThat(problem.at("/status").asInt()).isEqualTo(401);
        assertThat(problem.at("/requestId").asText()).isEqualTo("filter-test-0001");
        assertThat(response.getContentAsString()).doesNotContain(expired);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "Bearer not-a-jwt",
                "Bearer ",
                "Bearer",
                "Basic YWRhOnNlY3JldA==",
                "eyJhbGciOiJIUzI1NiJ9.e30.c2ln",
                "Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiI1YjBjM2E4ZS0yZjRkLTRlMWEtOWM3Ny0xZDJlM2Y0YTViNmMifQ.c2ln"
            })
    void should_reject_a_malformed_or_wrongly_signed_authorization(String header) throws Exception {
        rejected(header);
    }

    @Test
    void should_skip_auth_endpoints_even_with_a_bad_bearer() throws Exception {
        for (String path : new String[] {"/api/v1/auth/login", "/api/v1/auth/refresh", "/api/v1/auth/logout"}) {
            MockHttpServletRequest request = new MockHttpServletRequest("POST", path);
            request.addHeader("Authorization", "Bearer expired.or.garbage");
            MockFilterChain chain = new MockFilterChain();

            filter.doFilter(request, new MockHttpServletResponse(), chain);

            assertThat(chain.getRequest()).as(path).isNotNull();
            assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        }
    }

    @Test
    void should_not_skip_paths_that_only_start_like_auth() throws Exception {
        MockHttpServletRequest request = get("/api/v1/authors");
        request.addHeader("Authorization", "Bearer garbage");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        assertThat(response.getStatus()).isEqualTo(401);
    }

    private MockHttpServletResponse rejected(String authorization) throws Exception {
        MockHttpServletRequest request = get("/api/v1/users/ada");
        request.addHeader("Authorization", authorization);
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(chain.getRequest()).as("chain stops").isNull();
        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentType()).isEqualTo("application/problem+json");
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        return response;
    }

    private static MockHttpServletRequest get(String path) {
        return new MockHttpServletRequest("GET", path);
    }
}
