package com.xchallenge.shared.error;

import static org.assertj.core.api.Assertions.assertThat;

import com.xchallenge.shared.web.RequestId;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    record Body(@NotBlank String content, @Size(max = 3) String bio) {}

    @SuppressWarnings("unused")
    void endpoint(Body body) {}

    @Test
    void should_map_body_validation_errors_to_400_with_sorted_field_errors() throws Exception {
        BeanPropertyBindingResult result = new BeanPropertyBindingResult(new Body("", "toolong"), "body");
        result.addError(new org.springframework.validation.FieldError("body", "content", "must not be blank"));
        result.addError(new org.springframework.validation.FieldError("body", "bio", "size must be between 0 and 3"));
        MethodParameter parameter = new MethodParameter(getClass().getDeclaredMethod("endpoint", Body.class), 0);

        ProblemDetail problem = handler.handleInvalidBody(new MethodArgumentNotValidException(parameter, result));

        assertThat(problem.getStatus()).isEqualTo(400);
        assertThat(problem.getTitle()).isEqualTo("Bad Request");
        assertThat(problem.getProperties())
                .containsEntry(
                        "errors",
                        List.of(
                                new FieldError("bio", "size must be between 0 and 3"),
                                new FieldError("content", "must not be blank")));
    }

    @Test
    void should_add_the_current_request_id_to_every_problem() {
        MDC.put(RequestId.MDC_KEY, "handler-test-1234");
        try {
            ProblemDetail problem = handler.handleNotFound(new NotFoundException("Tweet not found"));

            assertThat(problem.getProperties()).containsEntry("requestId", "handler-test-1234");
        } finally {
            MDC.remove(RequestId.MDC_KEY);
        }
    }

    @Test
    void should_map_constraint_violations_to_400_using_the_leaf_property_name() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        var violations = validator.validate(new Body(" ", "ok"));

        ProblemDetail problem = handler.handleConstraintViolation(new ConstraintViolationException(violations));

        assertThat(problem.getStatus()).isEqualTo(400);
        assertThat(problem.getProperties()).containsKey("errors");
        @SuppressWarnings("unchecked")
        List<FieldError> errors = (List<FieldError>) problem.getProperties().get("errors");
        assertThat(errors).extracting(FieldError::field).containsExactly("content");
    }

    @Test
    void should_map_unreadable_body_to_400_without_echoing_parser_details() {
        var ex = new HttpMessageNotReadableException(
                "JSON parse error at line 1", new MockHttpInputMessage(new byte[0]));

        ProblemDetail problem = handler.handleMalformedRequest(ex);

        assertThat(problem.getStatus()).isEqualTo(400);
        assertThat(problem.getDetail()).isEqualTo("Malformed request");
    }

    @Test
    void should_map_domain_exceptions_to_their_status() {
        assertThat(handler.handleBadRequest(new BadRequestException("Invalid cursor")))
                .satisfies(p -> assertProblem(p, HttpStatus.BAD_REQUEST, "Invalid cursor"));
        assertThat(handler.handleNotFound(new NotFoundException("User not found")))
                .satisfies(p -> assertProblem(p, HttpStatus.NOT_FOUND, "User not found"));
        assertThat(handler.handleForbidden(new ForbiddenException("Not your tweet")))
                .satisfies(p -> assertProblem(p, HttpStatus.FORBIDDEN, "Not your tweet"));
        assertThat(handler.handleConflict(new ConflictException("Username taken")))
                .satisfies(p -> assertProblem(p, HttpStatus.CONFLICT, "Username taken"));
    }

    @Test
    void should_list_the_clashing_fields_in_a_409_when_the_conflict_names_them() {
        var errors = List.of(new FieldError("email", "already taken"), new FieldError("username", "already taken"));

        ProblemDetail problem =
                handler.handleConflict(new ConflictException("Email or username already taken", errors));

        assertProblem(problem, HttpStatus.CONFLICT, "Email or username already taken");
        assertThat(problem.getProperties()).containsEntry("errors", errors);
    }

    @Test
    void should_leave_errors_out_of_a_409_when_the_conflict_names_no_field() {
        ProblemDetail problem = handler.handleConflict(new ConflictException("Username taken"));

        // ProblemDetail has no properties map at all until one is set
        assertThat(problem.getProperties())
                .satisfiesAnyOf(
                        properties -> assertThat(properties).isNull(),
                        properties -> assertThat(properties).doesNotContainKey("errors"));
    }

    @Test
    void should_map_unauthorized_to_401_with_its_detail_and_the_request_id() {
        MDC.put(RequestId.MDC_KEY, "handler-test-401x");
        try {
            ProblemDetail problem = handler.handleUnauthorized(new UnauthorizedException("Invalid email or password"));

            assertProblem(problem, HttpStatus.UNAUTHORIZED, "Invalid email or password");
            assertThat(problem.getProperties()).containsEntry("requestId", "handler-test-401x");
        } finally {
            MDC.remove(RequestId.MDC_KEY);
        }
    }

    @Test
    void should_keep_the_404_of_a_route_that_does_not_exist() {
        MDC.put(RequestId.MDC_KEY, "handler-test-404x");
        try {
            ResponseEntity<ProblemDetail> response =
                    handler.handleSpringMvc(new NoResourceFoundException(HttpMethod.GET, "api/v1/nope"));

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
            assertThat(response.getBody().getStatus()).isEqualTo(404);
            assertThat(response.getBody().getTitle()).isEqualTo("Not Found");
            assertThat(response.getBody().getProperties()).containsEntry("requestId", "handler-test-404x");
        } finally {
            MDC.remove(RequestId.MDC_KEY);
        }
    }

    @Test
    void should_keep_the_405_and_its_allow_header() {
        ResponseEntity<ProblemDetail> response =
                handler.handleSpringMvc(new HttpRequestMethodNotSupportedException("POST", List.of("GET", "HEAD")));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);
        assertThat(response.getBody().getStatus()).isEqualTo(405);
        assertThat(response.getHeaders().getFirst(HttpHeaders.ALLOW)).contains("GET");
    }

    @Test
    void should_keep_the_415_of_an_unsupported_media_type() {
        ResponseEntity<ProblemDetail> response = handler.handleSpringMvc(
                new HttpMediaTypeNotSupportedException(MediaType.TEXT_PLAIN, List.of(MediaType.APPLICATION_JSON)));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
        assertThat(response.getBody().getStatus()).isEqualTo(415);
    }

    @Test
    void should_treat_a_servlet_exception_without_a_status_as_unexpected() {
        ResponseEntity<ProblemDetail> response =
                handler.handleSpringMvc(new jakarta.servlet.ServletException("SQL: select * from users"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertProblem(response.getBody(), HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected error");
    }

    @Test
    void should_hide_internal_details_of_unexpected_errors() {
        ProblemDetail problem = handler.handleUnexpected(new IllegalStateException("SQL: select * from users"));

        assertProblem(problem, HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected error");
    }

    private static void assertProblem(ProblemDetail problem, HttpStatus status, String detail) {
        assertThat(problem.getStatus()).isEqualTo(status.value());
        assertThat(problem.getTitle()).isEqualTo(status.getReasonPhrase());
        assertThat(problem.getDetail()).isEqualTo(detail);
    }
}
