package com.xchallenge.tweets.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TweetTest {

    private static final Instant NOW = Instant.parse("2026-12-16T10:00:00.123456789Z");

    @Test
    void should_keep_the_microseconds_postgres_can_store() {
        UUID author = UUID.randomUUID();

        Tweet tweet = Tweet.publish(author, "hola", NOW);

        assertThat(tweet.getAuthorId()).isEqualTo(author);
        assertThat(tweet.getContent()).isEqualTo("hola");
        assertThat(tweet.getCreatedAt()).isEqualTo(Instant.parse("2026-12-16T10:00:00.123456Z"));
        assertThat(tweet.isDeleted()).isFalse();
    }
}
