package com.xchallenge.tweets.api;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** What a tweet may contain (decisions D4, D5, D6). */
class CreateTweetRequestTest {

    private static final String EMOJI = "😀"; // one character, two UTF-16 units
    private static final Validator validator =
            Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void should_trim_the_content_and_keep_inner_line_breaks() {
        assertThat(new CreateTweetRequest(" \n hola\n\nmundo \t").content()).isEqualTo("hola\n\nmundo");
    }

    static Stream<String> validContents() {
        return Stream.of(
                "a",
                "a".repeat(280),
                EMOJI.repeat(280),
                "  " + "a".repeat(280) + "  ",
                "line\nbreak\r\n" + "a".repeat(200));
    }

    @ParameterizedTest
    @MethodSource("validContents")
    void should_accept_up_to_280_characters_after_trimming(String content) {
        assertThat(validator.validate(new CreateTweetRequest(content))).isEmpty();
    }

    static Stream<String> invalidContents() {
        return Stream.of(
                null,
                "",
                " \n\t ",
                "a".repeat(281),
                EMOJI.repeat(281),
                "a\nb".repeat(100),
                "nul \u0000 inside",
                "lone \uD83D surrogate",
                "lone \uDE00 surrogate");
    }

    @ParameterizedTest
    @MethodSource("invalidContents")
    void should_reject_blank_long_or_unstorable_content(String content) {
        assertThat(validator.validate(new CreateTweetRequest(content)))
                .hasSize(1)
                .extracting(ConstraintViolation::getPropertyPath)
                .hasToString("[content]");
    }
}
