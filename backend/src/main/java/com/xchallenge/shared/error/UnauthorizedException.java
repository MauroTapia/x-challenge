package com.xchallenge.shared.error;

/**
 * Credentials were presented but are not valid (failed login, rejected refresh token). Maps to 401.
 * Missing or invalid bearer tokens are rejected earlier, by the security filter chain.
 */
public class UnauthorizedException extends RuntimeException {

    public UnauthorizedException(String message) {
        super(message);
    }
}
