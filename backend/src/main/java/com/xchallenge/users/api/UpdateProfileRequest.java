package com.xchallenge.users.api;

import jakarta.validation.constraints.Pattern;

/**
 * Body of {@code PATCH /users/me}. A null field was not sent and keeps its value (D6). Both are trimmed on the way in, as
 * in the registration (D7).
 *
 * <p>The limits are patterns because a regular expression counts an emoji as one character, like the contract and
 * PostgreSQL; {@code @Size} counts it as two. They also leave out NUL, which PostgreSQL cannot store (D8).
 */
public record UpdateProfileRequest(
        @Pattern(regexp = "[^\\x00]{1,50}", message = "must have between 1 and 50 characters")
        String displayName,

        @Pattern(regexp = "[^\\x00]{0,160}", message = "must have at most 160 characters")
        String bio) {

    public UpdateProfileRequest {
        displayName = displayName == null ? null : displayName.strip();
        bio = bio == null ? null : bio.strip();
    }
}
