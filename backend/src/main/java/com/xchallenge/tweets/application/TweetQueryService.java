package com.xchallenge.tweets.application;

import com.xchallenge.shared.error.NotFoundException;
import com.xchallenge.tweets.infrastructure.TweetViewQueries;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reading tweets, as seen by a viewer who may be anonymous. */
@Service
@Transactional(readOnly = true)
public class TweetQueryService {

    private final TweetViewQueries views;

    public TweetQueryService(TweetViewQueries views) {
        this.views = views;
    }

    /** @throws NotFoundException if it never existed or is deleted */
    public TweetView get(UUID tweetId, Optional<UUID> viewer) {
        return views.findById(tweetId, viewer)
                .orElseThrow(() -> new NotFoundException(TweetCommandService.TWEET_NOT_FOUND));
    }
}
