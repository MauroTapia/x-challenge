package com.xchallenge.timeline.domain;

import java.time.Instant;
import java.util.UUID;

/** A tweet as the reader of a timeline sees it (data-model.md). Computed on read, never stored. */
public record TimelineTweet(
        UUID id,
        UUID authorId,
        String authorUsername,
        String authorDisplayName,
        String content,
        Instant createdAt,
        long likeCount,
        boolean likedByMe) {}
