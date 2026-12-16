package com.xchallenge.support;

import static org.assertj.core.api.Assertions.fail;

import com.atlassian.oai.validator.OpenApiInteractionValidator;
import com.atlassian.oai.validator.model.Request;
import com.atlassian.oai.validator.model.SimpleRequest;
import com.atlassian.oai.validator.model.SimpleResponse;
import com.atlassian.oai.validator.report.LevelResolver;
import com.atlassian.oai.validator.report.SimpleValidationReportFormat;
import com.atlassian.oai.validator.report.ValidationReport;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultMatcher;

/**
 * Golden rule I: validates a MockMvc exchange (request and response) against contracts/openapi.yaml.
 * Unknown paths, wrong status codes, missing fields or extra types all fail the test.
 *
 * <p>Usage: {@code mockMvc.perform(...).andExpect(contract.matches())}. For a test that sends a request which
 * breaks the contract on purpose (a 400 case), use {@code responseMatches()}: it skips the request and still
 * validates the status, headers and body of the response.
 */
public final class ContractValidator {

    private static final String SPEC_RESOURCE = "static/openapi.yaml";

    private final OpenApiInteractionValidator validator;

    private ContractValidator(OpenApiInteractionValidator validator) {
        this.validator = validator;
    }

    public static ContractValidator fromClasspath() {
        return new ContractValidator(OpenApiInteractionValidator.createForInlineApiSpecification(readSpec())
                .withBasePathOverride("/api/v1")
                // Merges each allOf into one schema. Otherwise every branch rejects the fields of the others as
                // undeclared.
                .withResolveCombinators(true)
                // Authentication is asserted by our own tests (401 cases), not by the contract validator.
                .withLevelResolver(LevelResolver.create()
                        .withLevel("validation.request.security", ValidationReport.Level.IGNORE)
                        .build())
                .build());
    }

    public ResultMatcher matches() {
        return this::assertMatches;
    }

    public void assertMatches(MvcResult result) {
        ValidationReport report = validator.validate(toRequest(result.getRequest()), toResponse(result.getResponse()));
        if (report.hasErrors()) {
            fail(
                    "Exchange does not match contracts/openapi.yaml:%n%s",
                    SimpleValidationReportFormat.getInstance().apply(report));
        }
    }

    public ResultMatcher responseMatches() {
        return this::assertResponseMatches;
    }

    public void assertResponseMatches(MvcResult result) {
        MockHttpServletRequest request = result.getRequest();
        ValidationReport report = validator.validateResponse(
                request.getRequestURI(), Request.Method.valueOf(request.getMethod()), toResponse(result.getResponse()));
        if (report.hasErrors()) {
            fail(
                    "Response does not match contracts/openapi.yaml:%n%s",
                    SimpleValidationReportFormat.getInstance().apply(report));
        }
    }

    private static SimpleRequest toRequest(MockHttpServletRequest request) {
        SimpleRequest.Builder builder = new SimpleRequest.Builder(request.getMethod(), request.getRequestURI());
        for (String name : Collections.list(request.getHeaderNames())) {
            builder.withHeader(name, Collections.list(request.getHeaders(name)).toArray(String[]::new));
        }
        request.getParameterMap().forEach(builder::withQueryParam);
        byte[] body = request.getContentAsByteArray();
        if (body != null && body.length > 0) {
            builder.withBody(new String(body, StandardCharsets.UTF_8));
        }
        return builder.build();
    }

    private static SimpleResponse toResponse(MockHttpServletResponse response) {
        SimpleResponse.Builder builder = SimpleResponse.Builder.status(response.getStatus());
        for (String name : response.getHeaderNames()) {
            builder.withHeader(name, response.getHeaders(name).toArray(String[]::new));
        }
        try {
            String body = response.getContentAsString(StandardCharsets.UTF_8);
            if (!body.isEmpty()) {
                builder.withBody(body);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return builder.build();
    }

    private static String readSpec() {
        try (InputStream in = ContractValidator.class.getClassLoader().getResourceAsStream(SPEC_RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException(SPEC_RESOURCE + " not on the classpath; it is copied from contracts/");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
