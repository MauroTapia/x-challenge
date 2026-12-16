package com.xchallenge.timeline;

import com.xchallenge.auth.infrastructure.security.JwtService;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Data for the timeline tests, written with SQL: the modules that own these tables are other lanes. Users it creates
 * use {@link #DOMAIN}; call {@link #clean()} after each test.
 */
final class TimelineFixture {

    static final String DOMAIN = "@timeline-it.test";

    private final JdbcTemplate jdbc;
    private final JwtService jwtService;

    TimelineFixture(JdbcTemplate jdbc, JwtService jwtService) {
        this.jdbc = jdbc;
        this.jwtService = jwtService;
    }

    UUID user(String username) {
        UUID id = UUID.randomUUID();
        jdbc.update(
                "insert into users (id, username, email, password_hash, display_name) values (?, ?, ?, 'x', ?)",
                id,
                username,
                username + DOMAIN,
                "Name of " + username);
        return id;
    }

    UUID tweet(UUID author, String content, Instant createdAt) {
        UUID id = UUID.randomUUID();
        jdbc.update(
                "insert into tweets (id, author_id, content, created_at) values (?, ?, ?, ?)",
                id,
                author,
                content,
                OffsetDateTime.ofInstant(createdAt, ZoneOffset.UTC));
        return id;
    }

    void delete(UUID tweet) {
        jdbc.update("update tweets set deleted_at = now() where id = ?", tweet);
    }

    void follow(UUID follower, UUID followee) {
        jdbc.update("insert into follows (follower_id, followee_id) values (?, ?)", follower, followee);
    }

    void unfollow(UUID follower, UUID followee) {
        jdbc.update("delete from follows where follower_id = ? and followee_id = ?", follower, followee);
    }

    void like(UUID user, UUID tweet) {
        jdbc.update("insert into likes (user_id, tweet_id) values (?, ?)", user, tweet);
    }

    String bearer(UUID user) {
        return "Bearer " + jwtService.issue(user).value();
    }

    void clean() {
        jdbc.update("delete from users where email like ?", "%" + DOMAIN); // cascades to tweets, follows and likes
    }
}
