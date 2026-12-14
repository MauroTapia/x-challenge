package com.xchallenge.shared.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RequestIdFilterTest {

    private static final String UUID_PATTERN = "^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$";

    private final RequestIdFilter filter = new RequestIdFilter();
    private final MockHttpServletResponse response = new MockHttpServletResponse();
    private final AtomicReference<String> mdcDuringChain = new AtomicReference<>();
    private final FilterChain recordingChain = (req, res) -> mdcDuringChain.set(MDC.get(RequestId.MDC_KEY));

    @Test
    void should_echo_a_valid_incoming_request_id_and_expose_it_in_the_mdc() throws Exception {
        MockHttpServletRequest request = requestWithId("client-abc-12345");

        filter.doFilter(request, response, recordingChain);

        assertThat(response.getHeader(RequestId.HEADER)).isEqualTo("client-abc-12345");
        assertThat(mdcDuringChain.get()).isEqualTo("client-abc-12345");
    }

    @Test
    void should_generate_a_uuid_when_the_request_has_no_id() throws Exception {
        filter.doFilter(new MockHttpServletRequest(), response, recordingChain);

        assertThat(response.getHeader(RequestId.HEADER)).matches(UUID_PATTERN);
        assertThat(mdcDuringChain.get()).isEqualTo(response.getHeader(RequestId.HEADER));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "short",
                "has spaces in it",
                "inject\nnewline-1234",
                "xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx"
            })
    void should_replace_an_invalid_request_id_with_a_uuid(String invalid) throws Exception {
        filter.doFilter(requestWithId(invalid), response, recordingChain);

        assertThat(response.getHeader(RequestId.HEADER)).matches(UUID_PATTERN);
    }

    @Test
    void should_set_the_header_before_the_chain_runs_so_early_error_responses_carry_it() throws Exception {
        AtomicReference<String> headerDuringChain = new AtomicReference<>();

        filter.doFilter(
                requestWithId("early-error-1234"),
                response,
                (req, res) -> headerDuringChain.set(response.getHeader(RequestId.HEADER)));

        assertThat(headerDuringChain.get()).isEqualTo("early-error-1234");
    }

    @Test
    void should_clear_the_mdc_after_the_request_even_when_the_chain_fails() {
        FilterChain failingChain = (req, res) -> {
            throw new ServletException("boom");
        };

        assertThatThrownBy(() -> filter.doFilter(requestWithId("failing-request-1"), response, failingChain))
                .isInstanceOf(ServletException.class);
        assertThat(MDC.get(RequestId.MDC_KEY)).isNull();
    }

    @Test
    void should_return_the_current_request_id_from_the_mdc() throws Exception {
        AtomicReference<String> current = new AtomicReference<>();

        filter.doFilter(requestWithId("current-id-12345"), response, (req, res) -> current.set(RequestId.current()));

        assertThat(current.get()).isEqualTo("current-id-12345");
        assertThat(RequestId.current()).isNull();
    }

    private static MockHttpServletRequest requestWithId(String id) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(RequestId.HEADER, id);
        return request;
    }
}
