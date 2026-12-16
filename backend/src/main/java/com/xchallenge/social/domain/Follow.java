package com.xchallenge.social.domain;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * One user follows another since {@code createdAt} (data-model.md). Plain ids, not JPA relations: {@code User} belongs
 * to the users module. Written by the single-statement queries of {@code FollowRepository}, so it has no factory.
 */
@Entity
@Table(name = "follows")
public class Follow {

    @EmbeddedId
    private FollowId id;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Follow() {
        // for JPA
    }
}
