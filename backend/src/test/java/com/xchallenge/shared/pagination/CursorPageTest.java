package com.xchallenge.shared.pagination;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class CursorPageTest {

    record Row(Instant createdAt, UUID id) {}

    private static List<Row> rows(int count) {
        Instant base = Instant.parse("2026-12-14T00:00:00Z");
        return IntStream.range(0, count)
                .mapToObj(i -> new Row(base.minusSeconds(i), UUID.randomUUID()))
                .toList();
    }

    @Test
    void should_expose_next_cursor_pointing_at_last_item_when_more_rows_exist() {
        List<Row> fetched = rows(4); // limit + 1

        CursorPage<UUID> page = CursorPage.of(fetched, 3, r -> new Cursor(r.createdAt(), r.id()), Row::id);

        assertThat(page.items())
                .hasSize(3)
                .containsExactly(
                        fetched.get(0).id(), fetched.get(1).id(), fetched.get(2).id());
        Row last = fetched.get(2);
        assertThat(CursorCodec.decode(page.nextCursor())).contains(new Cursor(last.createdAt(), last.id()));
    }

    @Test
    void should_have_null_next_cursor_on_the_last_page() {
        CursorPage<UUID> page = CursorPage.of(rows(2), 3, r -> new Cursor(r.createdAt(), r.id()), Row::id);

        assertThat(page.items()).hasSize(2);
        assertThat(page.nextCursor()).isNull();
    }

    @Test
    void should_handle_an_empty_result() {
        CursorPage<UUID> page = CursorPage.of(List.<Row>of(), 20, r -> new Cursor(r.createdAt(), r.id()), Row::id);

        assertThat(page.items()).isEmpty();
        assertThat(page.nextCursor()).isNull();
    }
}
