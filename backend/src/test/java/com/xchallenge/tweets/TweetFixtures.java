package com.xchallenge.tweets;

import com.xchallenge.auth.infrastructure.security.JwtService;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.jdbc.core.JdbcTemplate;

/** Rows for the tweets ITs, written with SQL so a test controls instants, deletions and likes. */
@TestComponent
class TweetFixtures {

    private final JdbcTemplate jdbc;
    private final JwtService jwtService;
    private final List<UUID> users = new ArrayList<>();

    TweetFixtures(JdbcTemplate jdbc, JwtService jwtService) {
        this.jdbc = jdbc;
        this.jwtService = jwtService;
    }

    /** A user whose display name is the username in upper case. */
    UUID user(String username) {
        UUID id = UUID.randomUUID();
        jdbc.update(
                "insert into users (id, username, email, password_hash, display_name) values (?, ?, ?, ?, ?)",
                id,
                username,
                id + "@tweets-it.test",
                "$2a$10$hash",
                username.toUpperCase());
        users.add(id);
        return id;
    }

    String bearer(UUID userId) {
        return "Bearer " + jwtService.issue(userId).value();
    }

    UUID tweet(UUID author, String content, Instant createdAt) {
        UUID id = UUID.randomUUID();
        jdbc.update(
                "insert into tweets (id, author_id, content, created_at) values (?, ?, ?, ?)",
                id,
                author,
                content,
                utc(createdAt));
        return id;
    }

    void markDeleted(UUID tweet, Instant deletedAt) {
        jdbc.update("update tweets set deleted_at = ? where id = ?", utc(deletedAt), tweet);
    }

    void like(UUID user, UUID tweet) {
        jdbc.update("insert into likes (user_id, tweet_id) values (?, ?)", user, tweet);
    }

    /** Null while the tweet is visible; fails if the row does not exist. */
    Instant deletedAt(UUID tweet) {
        OffsetDateTime at =
                jdbc.queryForObject("select deleted_at from tweets where id = ?", OffsetDateTime.class, tweet);
        return at == null ? null : at.toInstant();
    }

    int countTweets(UUID author) {
        return jdbc.queryForObject("select count(*) from tweets where author_id = ?", Integer.class, author);
    }

    /** Deletes the users it created; their tweets and likes go with them. */
    void cleanUp() {
        users.forEach(id -> jdbc.update("delete from users where id = ?", id));
        users.clear();
    }

    private static OffsetDateTime utc(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }
}
