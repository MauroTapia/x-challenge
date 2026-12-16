package com.xchallenge.social;

import com.xchallenge.auth.infrastructure.security.JwtService;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.jdbc.core.JdbcTemplate;

/** Users, tweets, follows and likes for the social ITs, written straight to the tables. */
@TestComponent
public class SocialFixtures {

    private static final String DOMAIN = "@social-it.test";

    private final JdbcTemplate jdbc;
    private final JwtService jwtService;

    public SocialFixtures(JdbcTemplate jdbc, JwtService jwtService) {
        this.jdbc = jdbc;
        this.jwtService = jwtService;
    }

    /** A stored account and the {@code Authorization} header of its session. */
    public record Person(UUID id, String username, String bearer) {}

    public Person user(String username) {
        return user(UUID.randomUUID(), username);
    }

    public Person user(UUID id, String username) {
        jdbc.update(
                "insert into users (id, username, email, password_hash, display_name) values (?, ?, ?, ?, ?)",
                id,
                username,
                username.toLowerCase() + DOMAIN,
                "$2a$10$hash",
                "The " + username);
        return new Person(id, username, "Bearer " + jwtService.issue(id).value());
    }

    public UUID tweet(Person author) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into tweets (id, author_id, content) values (?, ?, 'hello')", id, author.id());
        return id;
    }

    public UUID deletedTweet(Person author) {
        UUID id = tweet(author);
        jdbc.update("update tweets set deleted_at = now() where id = ?", id);
        return id;
    }

    public void follow(Person follower, Person followee, Instant at) {
        jdbc.update(
                "insert into follows (follower_id, followee_id, created_at) values (?, ?, ?)",
                follower.id(),
                followee.id(),
                Timestamp.from(at));
    }

    public void unfollow(Person follower, Person followee) {
        jdbc.update("delete from follows where follower_id = ? and followee_id = ?", follower.id(), followee.id());
    }

    public void like(Person user, UUID tweetId, Instant at) {
        jdbc.update(
                "insert into likes (user_id, tweet_id, created_at) values (?, ?, ?)",
                user.id(),
                tweetId,
                Timestamp.from(at));
    }

    public int follows(Person follower, Person followee) {
        return jdbc.queryForObject(
                "select count(*) from follows where follower_id = ? and followee_id = ?",
                Integer.class,
                follower.id(),
                followee.id());
    }

    public int followsBy(Person follower) {
        return jdbc.queryForObject("select count(*) from follows where follower_id = ?", Integer.class, follower.id());
    }

    public Instant followedAt(Person follower, Person followee) {
        return jdbc.queryForObject(
                        "select created_at from follows where follower_id = ? and followee_id = ?",
                        Timestamp.class,
                        follower.id(),
                        followee.id())
                .toInstant();
    }

    public int likes(Person user, UUID tweetId) {
        return jdbc.queryForObject(
                "select count(*) from likes where user_id = ? and tweet_id = ?", Integer.class, user.id(), tweetId);
    }

    public int likesOf(UUID tweetId) {
        return jdbc.queryForObject("select count(*) from likes where tweet_id = ?", Integer.class, tweetId);
    }

    public Instant likedAt(Person user, UUID tweetId) {
        return jdbc.queryForObject(
                        "select created_at from likes where user_id = ? and tweet_id = ?",
                        Timestamp.class,
                        user.id(),
                        tweetId)
                .toInstant();
    }

    /** Deletes the users of these tests; their tweets, follows and likes go with them (cascade). */
    public void deleteAll() {
        jdbc.update("delete from users where email like ?", "%" + DOMAIN);
    }
}
