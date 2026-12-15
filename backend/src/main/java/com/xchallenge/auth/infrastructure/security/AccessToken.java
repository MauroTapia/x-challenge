package com.xchallenge.auth.infrastructure.security;

/** A signed access token and its lifetime in seconds, as {@code AuthResponse.expiresIn} reports it. */
public record AccessToken(String value, long expiresInSeconds) {

    @Override
    public String toString() {
        return "AccessToken[value=***, expiresInSeconds=" + expiresInSeconds + "]"; // never log the token
    }
}
