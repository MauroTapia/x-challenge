package com.xchallenge.shared.error;

/** Authenticated but not the owner of the resource. Maps to 403. */
public class ForbiddenException extends RuntimeException {

    public ForbiddenException(String message) {
        super(message);
    }
}
