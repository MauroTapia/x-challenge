package com.xchallenge.tweets.application;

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

/** Publishing tweets. Logs ids only, never the text (D13). */
@Service
public class TweetCommandService {

    private static final Logger log = LoggerFactory.getLogger(TweetCommandService.class);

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
}
