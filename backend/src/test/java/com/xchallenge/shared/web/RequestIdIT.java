package com.xchallenge.shared.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.xchallenge.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** Rule XI.1/XI.2: every response carries X-Request-Id, and log lines carry the same id. */
@ExtendWith(OutputCaptureExtension.class)
class RequestIdIT extends IntegrationTest {

    @Test
    void should_echo_the_request_id_on_a_successful_response() throws Exception {
        mockMvc.perform(get("/actuator/health").header(RequestId.HEADER, "it-health-12345"))
                .andExpect(status().isOk())
                .andExpect(header().string(RequestId.HEADER, "it-health-12345"));
    }

    @Test
    void should_echo_the_request_id_on_a_401_from_the_security_chain() throws Exception {
        mockMvc.perform(get("/api/v1/timeline").header(RequestId.HEADER, "it-unauthorized-1"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(RequestId.HEADER, "it-unauthorized-1"));
    }

    @Test
    void should_put_the_same_request_id_in_the_401_problem_body() throws Exception {
        mockMvc.perform(get("/api/v1/timeline").header(RequestId.HEADER, "it-problem-body-1"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.requestId").value("it-problem-body-1"));
    }

    @Test
    void should_generate_a_request_id_when_the_client_sends_none() throws Exception {
        String id = mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getHeader(RequestId.HEADER);

        assertThat(id).matches("^[0-9a-f-]{36}$");
    }

    @Test
    void should_include_the_request_id_in_log_lines(CapturedOutput output) throws Exception {
        String id = mockMvc.perform(get("/actuator/health").header(RequestId.HEADER, "bad id"))
                .andReturn()
                .getResponse()
                .getHeader(RequestId.HEADER);

        assertThat(output.getOut())
                .contains("[" + id + "]")
                .contains("Replaced invalid X-Request-Id")
                .doesNotContain("bad id");
    }
}
