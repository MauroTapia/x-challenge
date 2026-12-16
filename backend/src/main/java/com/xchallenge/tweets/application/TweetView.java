package com.xchallenge.tweets.application;

import com.xchallenge.users.application.UserAccount;
import java.time.Instant;
import java.util.UUID;

/** A visible tweet as one viewer sees it. {@code likedByMe} is false for an anonymous viewer. */
public record TweetView(
        UUID id, UserAccount author, String content, Instant createdAt, long likeCount, boolean likedByMe) {}
