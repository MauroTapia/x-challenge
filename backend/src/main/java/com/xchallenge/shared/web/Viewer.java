package com.xchallenge.shared.web;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Who is making the current request: a signed-in user or an anonymous visitor (research R6). Resolved by the
 * auth module from the access token and injected into controllers, so other modules never depend on Spring
 * Security. Services receive {@code viewer.userId()} to compute {@code followedByMe}/{@code likedByMe}.
 */
public record Viewer(Optional<UUID> userId) {

    private static final Viewer ANONYMOUS = new Viewer(Optional.empty());

    public Viewer {
        Objects.requireNonNull(userId, "userId");
    }

    public static Viewer anonymous() {
        return ANONYMOUS;
    }

    public static Viewer of(UUID userId) {
        return new Viewer(Optional.of(userId));
    }

    public boolean isAnonymous() {
        return userId.isEmpty();
    }
}
