package com.xchallenge.auth.application;

import java.util.UUID;

/**
 * Outcome of presenting a refresh token (research R5). A rejection is a value, not an exception, so that a
 * revocation done while rejecting (reuse, T052) commits; the caller turns it into a 401 afterwards.
 */
public sealed interface RotationResult {

    /** The token was active: it is now {@code ROTATED} and {@code refreshToken} is its successor. */
    record Rotated(UUID userId, String refreshToken) implements RotationResult {

        @Override
        public String toString() {
            return "Rotated[userId=" + userId + ", refreshToken=***]";
        }
    }

    record Rejected(Reason reason) implements RotationResult {}

    enum Reason {
        /** No cookie. */
        MISSING,
        /** No stored token has this hash. */
        UNKNOWN,
        /** Stored, never revoked, past {@code expires_at}. */
        EXPIRED,
        /** Revoked by logout or by an earlier reuse ({@code LOGOUT}, {@code REUSE}): refused silently. */
        REVOKED,
        /** Already {@code ROTATED}: presented again, so it was stolen or replayed; its family is revoked (Q1). */
        REUSED
    }
}
