package com.xchallenge.social.application;

import com.xchallenge.shared.error.NotFoundException;
import com.xchallenge.social.domain.LikeId;
import com.xchallenge.social.infrastructure.LikeRepository;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Like and unlike. Both are idempotent (rule VII); a missing or deleted tweet is a 404 in both. */
@Service
public class LikeService {

    private final LikeRepository likes;
    private final Clock clock;

    public LikeService(LikeRepository likes, Clock clock) {
        this.likes = likes;
        this.clock = clock;
    }

    /** @throws NotFoundException if the tweet does not exist or is deleted */
    @Transactional
    public void like(UUID userId, UUID tweetId) {
        requireTweet(tweetId);
        likes.insertIfAbsent(userId, tweetId, clock.instant());
    }

    /** @throws NotFoundException if the tweet does not exist or is deleted */
    @Transactional
    public void unlike(UUID userId, UUID tweetId) {
        requireTweet(tweetId);
        likes.deleteIfPresent(new LikeId(userId, tweetId));
    }

    private void requireTweet(UUID tweetId) {
        if (!likes.existsTweet(tweetId)) {
            throw new NotFoundException("Tweet not found");
        }
    }
}
