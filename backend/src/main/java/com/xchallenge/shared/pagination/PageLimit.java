package com.xchallenge.shared.pagination;

import com.xchallenge.shared.error.BadRequestException;

/** Validates the {@code limit} query parameter: 1..50, default 20. */
public final class PageLimit {

    public static final int DEFAULT = 20;
    public static final int MAX = 50;

    private PageLimit() {
    }

    public static int resolve(Integer requested) {
        if (requested == null) {
            return DEFAULT;
        }
        if (requested < 1 || requested > MAX) {
            throw new BadRequestException("limit must be between 1 and " + MAX);
        }
        return requested;
    }
}
