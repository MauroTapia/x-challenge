package com.xchallenge.social.domain;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * A user likes a tweet since {@code createdAt} (data-model.md). Plain ids, not JPA relations: users and tweets belong
 * to other modules. Written by the single-statement queries of {@code LikeRepository}, so it has no factory.
 */
@Entity
@Table(name = "likes")
public class Like {

    @EmbeddedId
    private LikeId id;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Like() {
        // for JPA
    }
}
