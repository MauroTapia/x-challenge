package com.xchallenge.shared.error;

/** A business rule rejected the request (e.g. following yourself, malformed cursor). Maps to 400. */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
