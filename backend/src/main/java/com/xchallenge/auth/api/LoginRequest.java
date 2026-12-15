package com.xchallenge.auth.api;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

/** Body of {@code POST /auth/login}. The email is trimmed on the way in (Q7). */
public record LoginRequest(
        @NotBlank @Email String email, @NotEmpty String password) {

    public LoginRequest {
        email = email == null ? null : email.strip();
    }

    @Override
    public String toString() {
        return "LoginRequest[***]"; // never log email or password (XI.5)
    }
}
