package com.xchallenge.support;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MvcResult;

class ContractValidatorTest {

    private static final ContractValidator contract = ContractValidator.fromClasspath();

    private static final String INVALID_LOGIN = "{\"email\":\"ada@example.com\",\"password\":\"\"}";
    private static final String VALIDATION_PROBLEM =
            "{\"type\":\"about:blank\",\"title\":\"Bad Request\",\"status\":400,"
                    + "\"requestId\":\"req-12345678\",\"errors\":[{\"field\":\"password\",\"message\":\"must not be empty\"}]}";

    private static final String PROFILE = "{\"id\":\"7f1c1f0e-5f0b-4a53-9d0a-0c8f2b1d9e11\",\"username\":\"Ada_L\","
            + "\"displayName\":\"Ada\",\"bio\":\"\",\"createdAt\":\"2026-12-16T10:00:00Z\",\"followersCount\":2,"
            + "\"followingCount\":1,\"tweetsCount\":3,\"followedByMe\":false}";

    @Test
    void should_fail_the_whole_exchange_when_the_request_breaks_the_contract() {
        MvcResult result = exchange(INVALID_LOGIN, 400, VALIDATION_PROBLEM);

        assertThatThrownBy(() -> contract.assertMatches(result)).hasMessageContaining("[REQUEST]");
    }

    @Test
    void should_accept_a_valid_response_to_a_request_that_breaks_the_contract() {
        MvcResult result = exchange(INVALID_LOGIN, 400, VALIDATION_PROBLEM);

        assertThatCode(() -> contract.assertResponseMatches(result)).doesNotThrowAnyException();
    }

    @Test
    void should_still_reject_a_status_the_operation_does_not_declare() {
        MvcResult result = exchange(INVALID_LOGIN, 418, VALIDATION_PROBLEM.replace("400", "418"));

        assertThatThrownBy(() -> contract.assertResponseMatches(result)).hasMessageContaining("[RESPONSE]");
    }

    @Test
    void should_still_reject_a_response_body_that_breaks_the_schema() {
        MvcResult result = exchange(INVALID_LOGIN, 400, "{\"status\":400}");

        assertThatThrownBy(() -> contract.assertResponseMatches(result)).hasMessageContaining("[RESPONSE]");
    }

    // UserProfile is an allOf: without merging its branches, each one rejects the fields of the other
    @Test
    void should_accept_a_response_whose_schema_is_an_all_of() {
        assertThatCode(() -> contract.assertMatches(profile(PROFILE))).doesNotThrowAnyException();
    }

    @Test
    void should_still_reject_an_undeclared_field_in_an_all_of() {
        MvcResult result = profile(PROFILE.replace("{", "{\"email\":\"ada@example.com\","));

        assertThatThrownBy(() -> contract.assertMatches(result))
                .hasMessageContaining("not allowed by the schema: [\"email\"]");
    }

    @Test
    void should_still_reject_a_missing_field_in_either_branch_of_an_all_of() {
        assertThatThrownBy(() -> contract.assertMatches(profile(PROFILE.replace("\"username\":\"Ada_L\",", ""))))
                .hasMessageContaining("username");
        assertThatThrownBy(() -> contract.assertMatches(profile(PROFILE.replace("\"tweetsCount\":3,", ""))))
                .hasMessageContaining("tweetsCount");
    }

    private static MvcResult profile(String body) {
        return exchange(new MockHttpServletRequest("GET", "/api/v1/users/Ada_L"), 200, "application/json", body);
    }

    private static MvcResult exchange(String requestBody, int status, String responseBody) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        request.setContentType("application/json");
        request.setContent(requestBody.getBytes(StandardCharsets.UTF_8));
        return exchange(request, status, "application/problem+json", responseBody);
    }

    private static MvcResult exchange(
            MockHttpServletRequest request, int status, String contentType, String responseBody) {
        MockHttpServletResponse response = new MockHttpServletResponse();
        response.setStatus(status);
        response.setContentType(contentType);
        response.setHeader("X-Request-Id", "req-12345678");
        response.setCharacterEncoding("UTF-8");
        try {
            response.getWriter().write(responseBody);
            response.getWriter().flush();
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        MvcResult result = mock(MvcResult.class);
        when(result.getRequest()).thenReturn(request);
        when(result.getResponse()).thenReturn(response);
        return result;
    }
}
