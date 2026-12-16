package com.xchallenge.tweets.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;

/**
 * A tweet, for writing (data-model.md); reads use {@code TweetView}. {@code parent_id} is not mapped: reply threads are
 * out of scope (D12).
 */
@Entity
@Table(name = "tweets")
public class Tweet {

    @Id
    @UuidGenerator
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    /** A plain id, not a JPA relation: {@code User} belongs to the users module. */
    @Column(name = "author_id", nullable = false, updatable = false)
    private UUID authorId;

    @Column(name = "content", nullable = false, updatable = false, length = 280)
    private String content;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Null while the tweet is visible. */
    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected Tweet() {
        // for JPA
    }

    private Tweet(UUID authorId, String content, Instant createdAt) {
        this.authorId = authorId;
        this.content = content;
        this.createdAt = createdAt;
    }

    /** A new tweet, with {@code now} in the microseconds PostgreSQL stores, so it reads back equal (D10). */
    public static Tweet publish(UUID authorId, String content, Instant now) {
        return new Tweet(authorId, content, now.truncatedTo(ChronoUnit.MICROS));
    }

    /** Soft delete. Returns whether this call deleted it: repeating it keeps the first time (D2). */
    public boolean delete(Instant now) {
        if (isDeleted()) {
            return false;
        }
        deletedAt = now;
        return true;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public UUID getId() {
        return id;
    }

    public UUID getAuthorId() {
        return authorId;
    }

    public String getContent() {
        return content;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }
}
