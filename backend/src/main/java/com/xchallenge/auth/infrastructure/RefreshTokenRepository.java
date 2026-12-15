package com.xchallenge.auth.infrastructure;

import com.xchallenge.auth.domain.RefreshToken;
import com.xchallenge.auth.domain.RevokedReason;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Refresh tokens. The updates are the atomic steps of rotation, logout and reuse handling (research R5). */
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    /**
     * Marks the token {@code ROTATED} only if it is still active and not expired. The row lock taken by this
     * update makes exactly one of two concurrent rotations of the same token win.
     *
     * @return 1 if this call rotated the token, 0 if it was missing, expired or already revoked
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(
            "update RefreshToken t set t.revokedAt = :now, t.revokedReason = com.xchallenge.auth.domain.RevokedReason.ROTATED"
                    + " where t.tokenHash = :tokenHash and t.revokedAt is null and t.expiresAt > :now")
    int rotateIfActive(@Param("tokenHash") String tokenHash, @Param("now") Instant now);

    /**
     * Revokes every still-active token of a family with {@code reason} ({@code LOGOUT} or {@code REUSE}).
     *
     * @return how many tokens were revoked
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update RefreshToken t set t.revokedAt = :now, t.revokedReason = :reason"
            + " where t.familyId = :familyId and t.revokedAt is null")
    int revokeActiveInFamily(
            @Param("familyId") UUID familyId, @Param("reason") RevokedReason reason, @Param("now") Instant now);
}
