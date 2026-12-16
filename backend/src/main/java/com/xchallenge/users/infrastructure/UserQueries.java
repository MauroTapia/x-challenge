package com.xchallenge.users.infrastructure;

import com.xchallenge.shared.pagination.Cursor;
import com.xchallenge.users.domain.UserProfile;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Reads that need more than the {@code users} table (constitution, rule III: {@code SELECT} only on {@code follows} and
 * {@code tweets}, which other modules own).
 */
@Repository
public class UserQueries {

    /** A null {@code :viewerId} (a visitor) equals no follower, so {@code followed_by_me} is false (research R2). */
    private static final String SELECT_PROFILE = """
            select u.id, u.username, u.display_name, u.bio, u.created_at,
                   (select count(*) from follows f where f.followee_id = u.id) as followers_count,
                   (select count(*) from follows f where f.follower_id = u.id) as following_count,
                   (select count(*) from tweets t where t.author_id = u.id and t.deleted_at is null) as tweets_count,
                   exists (select 1 from follows f
                           where f.follower_id = cast(:viewerId as uuid) and f.followee_id = u.id) as followed_by_me
            from users u
            """;

    /** A user found by {@link #search}, with the position its page cursor needs. */
    public record Match(UUID id, String username, String displayName, Instant createdAt) {}

    private final JdbcClient jdbc;

    public UserQueries(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** The profile with this username, whatever its case, as {@code viewerId} sees it. */
    public Optional<UserProfile> findProfileByUsername(String username, Optional<UUID> viewerId) {
        return jdbc.sql(SELECT_PROFILE + "where lower(u.username) = lower(:username)")
                .param("username", username)
                .param("viewerId", viewerId.orElse(null), Types.OTHER)
                .query(UserQueries::toProfile)
                .optional();
    }

    /** The profile of this account as its own owner sees it. */
    public Optional<UserProfile> findProfileById(UUID id) {
        return jdbc.sql(SELECT_PROFILE + "where u.id = :viewerId")
                .param("viewerId", id)
                .query(UserQueries::toProfile)
                .optional();
    }

    /**
     * Users whose username or display name contains {@code text}, ignoring case, newest first (research R4).
     *
     * @param after position of the last user of the previous page; empty for the first page
     */
    public List<Match> search(String text, Optional<Cursor> after, int limit) {
        var query = jdbc.sql("""
                        select id, username, display_name, created_at
                        from users
                        where (username ilike :pattern or display_name ilike :pattern)
                        %s
                        order by created_at desc, id desc
                        limit :limit
                        """.formatted(after.isPresent() ? "and (created_at, id) < (:createdAt, :id)" : ""))
                .param("pattern", "%" + escapeWildcards(text) + "%")
                .param("limit", limit);
        if (after.isPresent()) {
            query = query.param("createdAt", after.get().createdAt().atOffset(ZoneOffset.UTC))
                    .param("id", after.get().id());
        }
        return query.query(UserQueries::toMatch).list();
    }

    /** The text as a literal inside a {@code LIKE} pattern: {@code _} is common in usernames (D3). */
    private static String escapeWildcards(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static Match toMatch(ResultSet row, int rowNumber) throws SQLException {
        return new Match(
                row.getObject("id", UUID.class),
                row.getString("username"),
                row.getString("display_name"),
                row.getObject("created_at", OffsetDateTime.class).toInstant());
    }

    private static UserProfile toProfile(ResultSet row, int rowNumber) throws SQLException {
        return new UserProfile(
                row.getObject("id", UUID.class),
                row.getString("username"),
                row.getString("display_name"),
                row.getString("bio"),
                row.getObject("created_at", OffsetDateTime.class).toInstant(),
                row.getLong("followers_count"),
                row.getLong("following_count"),
                row.getLong("tweets_count"),
                row.getBoolean("followed_by_me"));
    }
}
