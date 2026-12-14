package com.xchallenge.shared.pagination;

import java.util.List;
import java.util.function.Function;

/**
 * Response body for every list endpoint: {@code { items, nextCursor }}.
 *
 * @param nextCursor {@code null} on the last page
 */
public record CursorPage<T>(List<T> items, String nextCursor) {

    /**
     * Builds a page from {@code limit + 1} fetched rows: the extra row only signals that a next page exists.
     */
    public static <R, T> CursorPage<T> of(List<R> rowsPlusOne, int limit, Function<R, Cursor> cursorOf,
                                          Function<R, T> mapper) {
        boolean hasMore = rowsPlusOne.size() > limit;
        List<R> rows = hasMore ? rowsPlusOne.subList(0, limit) : rowsPlusOne;
        String next = hasMore ? CursorCodec.encode(cursorOf.apply(rows.get(rows.size() - 1))) : null;
        return new CursorPage<>(rows.stream().map(mapper).toList(), next);
    }
}
