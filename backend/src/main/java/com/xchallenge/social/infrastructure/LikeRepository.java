package com.xchallenge.social.infrastructure;

import com.xchallenge.social.domain.Like;
import com.xchallenge.social.domain.LikeId;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Likes. Each write is one atomic statement, safe to repeat and to run concurrently (research R1, R2). Reads
 * {@code tweets}, owned by the tweets module, with SELECT only (docs/orca-lanes.md).
 */
public interface LikeRepository extends Repository<Like, LikeId> {

    /** Stores the like; if it already exists, changes nothing, not even its date. */
    @Modifying
    @Query(value = """
                    insert into likes (user_id, tweet_id, created_at)
                    values (:userId, :tweetId, :now)
                    on conflict do nothing
                    """, nativeQuery = true)
    void insertIfAbsent(@Param("userId") UUID userId, @Param("tweetId") UUID tweetId, @Param("now") Instant now);

    /** Removes the like if it exists. */
    @Modifying
    @Query("delete from Like l where l.id = :id")
    void deleteIfPresent(@Param("id") LikeId id);

    /** Whether the tweet exists and is not deleted. */
    @Query(
            value = "select exists (select 1 from tweets where id = :tweetId and deleted_at is null)",
            nativeQuery = true)
    boolean existsTweet(@Param("tweetId") UUID tweetId);
}
