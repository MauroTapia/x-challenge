package com.xchallenge.users.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * A profile as a given viewer sees it: the public side of a user plus counts computed when read (data-model.md). Read
 * model, never stored.
 *
 * @param followedByMe whether the viewer follows this user; false for a visitor and for one's own profile
 */
public record UserProfile(
        UUID id,
        String username,
        String displayName,
        String bio,
        Instant createdAt,
        long followersCount,
        long followingCount,
        long tweetsCount,
        boolean followedByMe) {}
