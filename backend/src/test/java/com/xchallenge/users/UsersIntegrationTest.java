package com.xchallenge.users;

import com.xchallenge.auth.infrastructure.security.JwtService;
import com.xchallenge.support.IntegrationTest;
import com.xchallenge.users.domain.User;
import com.xchallenge.users.infrastructure.UserRepository;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Base of the ITs of this module: creates users, follows and tweets, and deletes them after each test. Follows and
 * tweets are inserted with SQL because their modules own the endpoints that create them.
 */
abstract class UsersIntegrationTest extends IntegrationTest {

    protected static final Instant JOINED = Instant.parse("2026-12-16T10:00:00.123456Z");

    @Autowired
    protected UserRepository users;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    private JwtService jwtService;

    @AfterEach
    void deleteUsers() {
        jdbc.update("delete from users"); // follows and tweets go with them (ON DELETE CASCADE)
    }

    protected User user(String username, String displayName) {
        return user(username, displayName, JOINED);
    }

    protected User user(String username, String displayName, Instant createdAt) {
        return users.saveAndFlush(
                User.register(username, username + "@users-it.test", "$2a$10$hash", displayName, createdAt));
    }

    protected void follow(User follower, User followee) {
        jdbc.update("insert into follows (follower_id, followee_id) values (?, ?)", follower.getId(), followee.getId());
    }

    protected UUID tweet(User author) {
        return jdbc.queryForObject(
                "insert into tweets (author_id, content) values (?, 'hello') returning id", UUID.class, author.getId());
    }

    protected String bearer(User user) {
        return bearer(user.getId());
    }

    protected String bearer(UUID userId) {
        return "Bearer " + jwtService.issue(userId).value();
    }
}
