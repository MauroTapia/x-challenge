package com.xchallenge.tweets;

import com.xchallenge.support.IntegrationTest;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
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

    /**
     * What TweetCommandService logged. Not the whole output: AuthLoggingIT leaves Spring Web at DEBUG for the rest of
     * the run, and at that level Spring prints request bodies.
     */
    static List<String> ownLogLines(CapturedOutput output) {
        return output.getOut()
                .lines()
                .filter(line -> line.contains("TweetCommandService"))
                .toList();
    }
}
