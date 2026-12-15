package com.xchallenge.auth.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xchallenge.shared.web.RequestId;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.InsufficientAuthenticationException;

class ProblemSecurityHandlersTest {

    private final ObjectMapper objectMapper = Jackson2ObjectMapperBuilder.json().build();
    private final ProblemSecurityHandlers handlers = new ProblemSecurityHandlers(objectMapper);

    @Test
    void should_write_401_as_problem_details() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        handlers.commence(new MockHttpServletRequest(), response, new InsufficientAuthenticationException("no token"));

        assertProblem(response, 401, "Unauthorized");
    }

    @Test
    void should_write_403_as_problem_details() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        handlers.handle(new MockHttpServletRequest(), response, new AccessDeniedException("nope"));

        assertProblem(response, 403, "Forbidden");
    }

    @Test
    void should_include_the_request_id_in_security_problems() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        MDC.put(RequestId.MDC_KEY, "security-test-123");
        try {
            handlers.commence(new MockHttpServletRequest(), response, new InsufficientAuthenticationException("no"));
        } finally {
            MDC.remove(RequestId.MDC_KEY);
        }

        JsonNode body = objectMapper.readTree(response.getContentAsString());
        assertThat(body.get("requestId").asText()).isEqualTo("security-test-123");
    }

    private void assertProblem(MockHttpServletResponse response, int status, String title) throws Exception {
        assertThat(response.getStatus()).isEqualTo(status);
        assertThat(response.getContentType()).isEqualTo("application/problem+json");
        JsonNode body = objectMapper.readTree(response.getContentAsString());
        assertThat(body.get("status").asInt()).isEqualTo(status);
        assertThat(body.get("title").asText()).isEqualTo(title);
        assertThat(body.get("type").asText()).isEqualTo("about:blank");
    }
}
