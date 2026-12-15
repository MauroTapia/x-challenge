package com.xchallenge.auth.domain;

/** Why a refresh token stopped being active (data-model.md). Stored as its name in {@code revoked_reason}. */
public enum RevokedReason {
    /** Replaced by its successor on refresh. Presenting it again is reuse. */
    ROTATED,
    /** The session was closed by logout. */
    LOGOUT,
    /** The family was revoked because a rotated token was presented again. */
    REUSE
}
