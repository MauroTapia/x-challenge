package com.xchallenge.social.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.util.UUID;

/** Who likes what: the primary key of {@link Like}, so a pair exists at most once (rule VII). */
@Embeddable
public record LikeId(
        @Column(name = "user_id", nullable = false, updatable = false)
        UUID userId,

        @Column(name = "tweet_id", nullable = false, updatable = false)
        UUID tweetId) {}
