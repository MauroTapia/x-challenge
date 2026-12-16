package com.xchallenge.users.api;

import com.xchallenge.users.domain.UserProfile;
import java.time.Instant;
import java.util.UUID;

/** Contract {@code UserProfile}. */
public record UserProfileResponse(
        UUID id,
        String username,
        String displayName,
        String bio,
        Instant createdAt,
        long followersCount,
        long followingCount,
        long tweetsCount,
        boolean followedByMe) {

    static UserProfileResponse of(UserProfile profile) {
        return new UserProfileResponse(
                profile.id(),
                profile.username(),
                profile.displayName(),
                profile.bio(),
                profile.createdAt(),
                profile.followersCount(),
                profile.followingCount(),
                profile.tweetsCount(),
                profile.followedByMe());
    }
}
