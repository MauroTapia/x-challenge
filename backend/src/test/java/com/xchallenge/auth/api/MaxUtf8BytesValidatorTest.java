package com.xchallenge.auth.api;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

class MaxUtf8BytesValidatorTest {

    record Form(@MaxUtf8Bytes(72) String password) {}

    private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
    private static final Validator VALIDATOR = FACTORY.getValidator();

    @AfterAll
    static void close() {
        FACTORY.close();
    }

    @Test
    void should_accept_72_ascii_bytes() {
        assertThat(VALIDATOR.validate(new Form("a".repeat(72)))).isEmpty();
    }

    @Test
    void should_reject_73_ascii_bytes() {
        assertThat(VALIDATOR.validate(new Form("a".repeat(73)))).singleElement().satisfies(v -> {
            assertThat(v.getPropertyPath()).hasToString("password");
            assertThat(v.getMessage()).isEqualTo("must be at most 72 bytes in UTF-8");
        });
    }

    @Test
    void should_reject_25_three_byte_characters_although_they_are_only_25_characters() {
        String password = "€".repeat(25); // 75 bytes

        assertThat(VALIDATOR.validate(new Form(password))).hasSize(1);
    }

    @Test
    void should_accept_24_three_byte_characters() {
        assertThat(VALIDATOR.validate(new Form("€".repeat(24)))).isEmpty(); // 72 bytes
    }

    @Test
    void should_leave_null_to_not_null() {
        assertThat(VALIDATOR.validate(new Form(null))).isEmpty();
    }
}
