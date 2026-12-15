package com.xchallenge.auth.api;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /auth/register}, constraints as in the contract. Email and display name are trimmed on the
 * way in (Q7), so " ada@example.com " is a valid email and a display name of spaces is blank. The password is
 * limited to 72 bytes in UTF-8 as well as 72 characters (Q6).
 */
public record RegisterRequest(
        @NotBlank @Email @Size(max = 254) String email,
        @NotNull @Size(min = 8, max = 72) @MaxUtf8Bytes(72) String password,
        @NotNull @Pattern(regexp = "^[A-Za-z0-9_]{3,15}$") String username,
        @NotBlank @Size(max = 50) String displayName) {

    public RegisterRequest {
        email = email == null ? null : email.strip();
        displayName = displayName == null ? null : displayName.strip();
    }

    @Override
    public String toString() {
        return "RegisterRequest[username=" + username + "]"; // never log email or password (XI.5)
    }
}
