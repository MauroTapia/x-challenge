package com.xchallenge.social.infrastructure;

import com.xchallenge.social.domain.Follow;
import com.xchallenge.social.domain.FollowId;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Follows. Each write is one atomic statement, safe to repeat and to run concurrently (research R1, R2). */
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
}
