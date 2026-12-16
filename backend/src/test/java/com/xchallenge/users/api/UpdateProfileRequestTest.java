package com.xchallenge.users.api;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class UpdateProfileRequestTest {

    private static final Validator VALIDATOR =
            Validation.buildDefaultValidatorFactory().getValidator();
    private static final String EMOJI = "🦀"; // one character for the contract, two Java chars

    @Test
    void should_trim_both_fields_and_keep_line_breaks_inside_the_bio() {
        UpdateProfileRequest request = new UpdateProfileRequest("  Ada L  ", "\n one\ntwo  ");

        assertThat(request.displayName()).isEqualTo("Ada L");
        assertThat(request.bio()).isEqualTo("one\ntwo");
        assertThat(invalidFields(request)).isEmpty();
    }

    @Test
    void should_accept_fields_that_were_not_sent() {
        assertThat(invalidFields(new UpdateProfileRequest(null, null))).isEmpty();
    }

    @Test
    void should_accept_an_empty_bio() {
        assertThat(invalidFields(new UpdateProfileRequest(null, ""))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"a", EMOJI})
    void should_accept_the_maximum_length_counted_in_characters(String character) {
        assertThat(invalidFields(new UpdateProfileRequest(character.repeat(50), character.repeat(160))))
                .isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"a", EMOJI})
    void should_reject_one_character_over_the_maximum(String character) {
        assertThat(invalidFields(new UpdateProfileRequest(character.repeat(51), character.repeat(161))))
                .containsExactly("bio", "displayName");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void should_reject_a_blank_display_name(String displayName) {
        assertThat(invalidFields(new UpdateProfileRequest(displayName, null))).containsExactly("displayName");
    }

    @Test
    void should_reject_the_nul_character_that_postgres_cannot_store() {
        assertThat(invalidFields(new UpdateProfileRequest("A\0da", "b\0io"))).containsExactly("bio", "displayName");
    }

    private static List<String> invalidFields(UpdateProfileRequest request) {
        return VALIDATOR.validate(request).stream()
                .map(violation -> violation.getPropertyPath().toString())
                .sorted()
                .toList();
    }
}
