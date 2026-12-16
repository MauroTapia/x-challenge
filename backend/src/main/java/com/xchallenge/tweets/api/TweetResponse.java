package com.xchallenge.tweets.api;

import com.xchallenge.tweets.application.TweetView;
import com.xchallenge.users.application.UserAccount;
import java.time.Instant;
import java.util.UUID;

/** Contract {@code Tweet}; {@code author} is a UserSummary. */
public record TweetResponse(
        UUID id, Author author, String content, Instant createdAt, long likeCount, boolean likedByMe) {

    public record Author(UUID id, String username, String displayName) {

        static Author of(UserAccount account) {
            return new Author(account.id(), account.username(), account.displayName());
        }
    }

    static TweetResponse of(TweetView tweet) {
        return new TweetResponse(
                tweet.id(),
                Author.of(tweet.author()),
                tweet.content(),
                tweet.createdAt(),
                tweet.likeCount(),
                tweet.likedByMe());
    }
}
