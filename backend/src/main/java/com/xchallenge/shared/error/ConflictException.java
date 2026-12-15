package com.xchallenge.shared.error;

import java.util.List;

/**
 * A unique value is already taken (username, email). Maps to 409. When {@link #errors()} is not empty the
 * Problem lists each clashing field in {@code errors}.
 */
public class ConflictException extends RuntimeException {

    private final List<FieldError> errors;

    public ConflictException(String message) {
        this(message, List.of());
    }

    public ConflictException(String message, List<FieldError> errors) {
        super(message);
        this.errors = List.copyOf(errors);
    }

    public List<FieldError> errors() {
        return errors;
    }
}
