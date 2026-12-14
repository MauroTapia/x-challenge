package com.xchallenge.shared.error;

/** A unique value is already taken (username, email). Maps to 409. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
