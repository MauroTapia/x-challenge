package com.xchallenge.social.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.util.UUID;

/** Who follows whom: the primary key of {@link Follow}, so a pair exists at most once (rule VII). */
@Embeddable
public record FollowId(
        @Column(name = "follower_id", nullable = false, updatable = false)
        UUID followerId,

        @Column(name = "followee_id", nullable = false, updatable = false)
        UUID followeeId) {}
