package com.xchallenge.shared.pagination;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Keyset position of the last item of a page: {@code (createdAt, id)} (constitution, rule VI).
 * The next page is {@code WHERE (created_at, id) < (:createdAt, :id) ORDER BY created_at DESC, id DESC}.
 */
public record Cursor(Instant createdAt, UUID id) {

    public Cursor {
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(id, "id");
    }
}
