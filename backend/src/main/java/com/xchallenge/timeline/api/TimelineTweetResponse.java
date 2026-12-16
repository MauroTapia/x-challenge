package com.xchallenge.timeline.api;

import com.xchallenge.timeline.domain.TimelineTweet;
import java.time.Instant;
import java.util.UUID;

/** {@code Tweet} of the contract. */
public record TimelineTweetResponse(
        UUID id, AuthorResponse author, String content, Instant createdAt, long likeCount, boolean likedByMe) {

    /** {@code UserSummary} of the contract. */
    public record AuthorResponse(UUID id, String username, String displayName) {}

    static TimelineTweetResponse from(TimelineTweet tweet) {
        return new TimelineTweetResponse(
                tweet.id(),
                new AuthorResponse(tweet.authorId(), tweet.authorUsername(), tweet.authorDisplayName()),
                tweet.content(),
                tweet.createdAt(),
                tweet.likeCount(),
                tweet.likedByMe());
    }
}
