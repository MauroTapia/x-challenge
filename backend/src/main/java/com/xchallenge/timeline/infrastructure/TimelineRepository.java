package com.xchallenge.timeline.infrastructure;

import com.xchallenge.timeline.domain.TimelineTweet;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * The timeline, put together on read (RFC, fan-out on read). Only reads: {@code tweets}, {@code users}, {@code follows}
 * and {@code likes} belong to other modules (constitution III). One query per page, likes included.
 */
@Repository
public class TimelineRepository {

    private static final String TIMELINE = """
            SELECT t.id, t.content, t.created_at, u.id AS author_id, u.username, u.display_name,
                   (SELECT count(*) FROM likes l WHERE l.tweet_id = t.id) AS like_count,
                   EXISTS (SELECT 1 FROM likes l WHERE l.tweet_id = t.id AND l.user_id = :reader) AS liked_by_me
            FROM tweets t
            JOIN users u ON u.id = t.author_id
            WHERE t.deleted_at IS NULL
              AND t.author_id IN (SELECT f.followee_id FROM follows f WHERE f.follower_id = :reader
                                  UNION ALL
                                  SELECT CAST(:reader AS uuid))
            ORDER BY t.created_at DESC, t.id DESC
            LIMIT :rows
            """;

    private final JdbcClient jdbc;

    public TimelineRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** The newest {@code rows} tweets by {@code reader} and by those they follow. */
    public List<TimelineTweet> findTimeline(UUID reader, int rows) {
        return jdbc.sql(TIMELINE)
                .param("reader", reader)
                .param("rows", rows)
                .query(TimelineRepository::toTweet)
                .list();
    }

    private static TimelineTweet toTweet(ResultSet row, int rowNumber) throws SQLException {
        return new TimelineTweet(
                row.getObject("id", UUID.class),
                row.getObject("author_id", UUID.class),
                row.getString("username"),
                row.getString("display_name"),
                row.getString("content"),
                row.getObject("created_at", OffsetDateTime.class).toInstant(),
                row.getLong("like_count"),
                row.getBoolean("liked_by_me"));
    }
}
