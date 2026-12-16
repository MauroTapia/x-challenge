package com.xchallenge.tweets.infrastructure;

import com.xchallenge.shared.pagination.Cursor;
import com.xchallenge.tweets.application.TweetView;
import com.xchallenge.users.application.UserAccount;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Reads tweets with their author and likes in one query (research R1). Only {@code SELECT}s: {@code users} and
 * {@code likes} belong to other modules (constitution III).
 */
@Repository
public class TweetViewQueries {

    /** Every read starts here, so a deleted tweet is never shown. A null viewer matches no like. */
    private static final String SELECT_VISIBLE = """
            select t.id, t.content, t.created_at,
                   u.id as author_id, u.username, u.display_name,
                   (select count(*) from likes l where l.tweet_id = t.id) as like_count,
                   exists (select 1 from likes l where l.tweet_id = t.id and l.user_id = :viewer) as liked_by_me
            from tweets t
            join users u on u.id = t.author_id
            where t.deleted_at is null
            """;

    private final JdbcClient jdbc;

    public TweetViewQueries(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<TweetView> findById(UUID id, Optional<UUID> viewer) {
        return jdbc.sql(SELECT_VISIBLE + "and t.id = :id")
                .param("viewer", viewer.orElse(null), Types.OTHER)
                .param("id", id)
                .query(TweetViewQueries::toView)
                .optional();
    }

    /**
     * Up to {@code rows} tweets of {@code author}, newest first, that come after {@code after}; from the newest one
     * without it (constitution VI, research R2).
     */
    public List<TweetView> findByAuthor(UUID author, Optional<Cursor> after, int rows, Optional<UUID> viewer) {
        String keyset = after.isPresent() ? "and (t.created_at, t.id) < (:createdAt, :id)\n" : "";
        JdbcClient.StatementSpec query = jdbc.sql(SELECT_VISIBLE + "and t.author_id = :author\n" + keyset
                        + "order by t.created_at desc, t.id desc limit :rows")
                .param("viewer", viewer.orElse(null), Types.OTHER)
                .param("author", author)
                .param("rows", rows);
        if (after.isPresent()) {
            Cursor cursor = after.get();
            query = query.param("createdAt", cursor.createdAt().atOffset(ZoneOffset.UTC))
                    .param("id", cursor.id());
        }
        return query.query(TweetViewQueries::toView).list();
    }

    private static TweetView toView(ResultSet row, int rowNumber) throws SQLException {
        return new TweetView(
                row.getObject("id", UUID.class),
                new UserAccount(
                        row.getObject("author_id", UUID.class),
                        row.getString("username"),
                        row.getString("display_name")),
                row.getString("content"),
                row.getObject("created_at", OffsetDateTime.class).toInstant(),
                row.getLong("like_count"),
                row.getBoolean("liked_by_me"));
    }
}
