package com.xchallenge.tweets.application;

import com.xchallenge.shared.error.ForbiddenException;
import com.xchallenge.shared.error.NotFoundException;
import com.xchallenge.shared.error.UnauthorizedException;
import com.xchallenge.tweets.domain.Tweet;
import com.xchallenge.tweets.infrastructure.TweetRepository;
import com.xchallenge.users.application.UserAccount;
import com.xchallenge.users.application.UserAccountService;
import java.time.Clock;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Publishing and deleting tweets. Logs ids only, never the text (D13). */
@Service
public class TweetCommandService {

    private static final Logger log = LoggerFactory.getLogger(TweetCommandService.class);
    static final String TWEET_NOT_FOUND = "Tweet not found";

    private final TweetRepository tweets;
    private final UserAccountService accounts;
    private final Clock clock;

    public TweetCommandService(TweetRepository tweets, UserAccountService accounts, Clock clock) {
        this.tweets = tweets;
        this.accounts = accounts;
        this.clock = clock;
    }

    /**
     * Publishes {@code content}, already trimmed and validated, as {@code userId}.
     *
     * @throws UnauthorizedException if the account of the session no longer exists (D11)
     */
    @Transactional
    public TweetView create(UUID userId, String content) {
        UserAccount author = accounts.findAccount(userId)
                .orElseThrow(() -> new UnauthorizedException("The account of this session no longer exists"));
        Tweet tweet = tweets.save(Tweet.publish(userId, content, clock.instant()));
        log.info("tweet created tweetId={} userId={}", tweet.getId(), userId);
        return new TweetView(tweet.getId(), author, tweet.getContent(), tweet.getCreatedAt(), 0, false);
    }

    /**
     * Soft-deletes a tweet of {@code userId}. Repeating it changes nothing (D2).
     *
     * @throws NotFoundException if it never existed, or is someone else's and already deleted (D3)
     * @throws ForbiddenException if it is someone else's
     */
    @Transactional
    public void delete(UUID userId, UUID tweetId) {
        Tweet tweet = tweets.findById(tweetId).orElseThrow(() -> new NotFoundException(TWEET_NOT_FOUND));
        if (!tweet.getAuthorId().equals(userId)) {
            if (tweet.isDeleted()) {
                throw new NotFoundException(TWEET_NOT_FOUND);
            }
            throw new ForbiddenException("Only its author can delete this tweet");
        }
        if (tweet.delete(clock.instant())) {
            log.info("tweet deleted tweetId={} userId={}", tweetId, userId);
        }
    }
}
