package com.xchallenge.shared.error;

/** One entry of the {@code errors} array in a 400 or 409 Problem Details response. */
public record FieldError(String field, String message) {}
