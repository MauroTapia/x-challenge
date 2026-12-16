package com.xchallenge.social.infrastructure;

import com.xchallenge.social.domain.Follow;
import com.xchallenge.social.domain.FollowId;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Follows. Each write is one atomic statement, safe to repeat and to run concurrently (research R1, R2).
 * The lists are keyset queries (R3) that read {@code users}, owned by the users module, with SELECT only.
 */
public interface FollowRepository extends Repository<Follow, FollowId> {

    /** Stores the follow; if it already exists, changes nothing, not even its date. */
    @Modifying
    @Query(value = """
                    insert into follows (follower_id, followee_id, created_at)
                    values (:followerId, :followeeId, :now)
                    on conflict do nothing
                    """, nativeQuery = true)
    void insertIfAbsent(
            @Param("followerId") UUID followerId, @Param("followeeId") UUID followeeId, @Param("now") Instant now);

    /** Removes the follow if it exists. */
    @Modifying
    @Query("delete from Follow f where f.id = :id")
    void deleteIfPresent(@Param("id") FollowId id);

    /** First {@code limit} followers of a user, most recent follow first. */
    @Query(value = """
                    select u.id, u.username, u.display_name, f.created_at as followed_at
                    from follows f
                    join users u on u.id = f.follower_id
                    where f.followee_id = :followeeId
                    order by f.created_at desc, f.follower_id desc
                    limit :limit
                    """, nativeQuery = true)
    List<FollowedUserRow> findFollowers(@Param("followeeId") UUID followeeId, @Param("limit") int limit);

    /** The followers that come after the position {@code (createdAt, id)}. */
    @Query(value = """
                    select u.id, u.username, u.display_name, f.created_at as followed_at
                    from follows f
                    join users u on u.id = f.follower_id
                    where f.followee_id = :followeeId
                      and (f.created_at, f.follower_id) < (:createdAt, :id)
                    order by f.created_at desc, f.follower_id desc
                    limit :limit
                    """, nativeQuery = true)
    List<FollowedUserRow> findFollowersAfter(
            @Param("followeeId") UUID followeeId,
            @Param("createdAt") Instant createdAt,
            @Param("id") UUID id,
            @Param("limit") int limit);

    /** First {@code limit} users that a user follows, most recent follow first. */
    @Query(value = """
                    select u.id, u.username, u.display_name, f.created_at as followed_at
                    from follows f
                    join users u on u.id = f.followee_id
                    where f.follower_id = :followerId
                    order by f.created_at desc, f.followee_id desc
                    limit :limit
                    """, nativeQuery = true)
    List<FollowedUserRow> findFollowing(@Param("followerId") UUID followerId, @Param("limit") int limit);

    /** The followed users that come after the position {@code (createdAt, id)}. */
    @Query(value = """
                    select u.id, u.username, u.display_name, f.created_at as followed_at
                    from follows f
                    join users u on u.id = f.followee_id
                    where f.follower_id = :followerId
                      and (f.created_at, f.followee_id) < (:createdAt, :id)
                    order by f.created_at desc, f.followee_id desc
                    limit :limit
                    """, nativeQuery = true)
    List<FollowedUserRow> findFollowingAfter(
            @Param("followerId") UUID followerId,
            @Param("createdAt") Instant createdAt,
            @Param("id") UUID id,
            @Param("limit") int limit);
}
