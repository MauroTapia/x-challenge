package com.xchallenge.social.infrastructure;

import java.time.Instant;
import java.util.UUID;

/** A user of a followers or following list, with the date of the follow that puts them there (D8). */
public interface FollowedUserRow {

    UUID getId();

    String getUsername();

    String getDisplayName();

    Instant getFollowedAt();
}
