package com.xchallenge.tweets;

import com.xchallenge.support.IntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

/** Base of the tweets ITs, so they all share one Spring context and one database. */
@Import(TweetFixtures.class)
abstract class TweetIntegrationTest extends IntegrationTest {

    static final String TWEETS = "/api/v1/tweets";
    static final String TWEET = "/api/v1/tweets/{id}";

    @Autowired
    TweetFixtures given;

    @AfterEach
    void cleanUp() {
        given.cleanUp();
    }
}
