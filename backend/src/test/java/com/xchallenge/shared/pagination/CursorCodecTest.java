package com.xchallenge.shared.pagination;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.xchallenge.shared.error.BadRequestException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class CursorCodecTest {

    @Test
    void should_round_trip_a_cursor_keeping_microsecond_precision() {
        Cursor cursor = new Cursor(Instant.parse("2026-12-14T17:00:00.123456Z"), UUID.randomUUID());

        String encoded = CursorCodec.encode(cursor);

        assertThat(CursorCodec.decode(encoded)).contains(cursor);
    }

    @Test
    void should_produce_url_safe_opaque_strings() {
        String encoded = CursorCodec.encode(new Cursor(Instant.now(), UUID.randomUUID()));

        assertThat(encoded).matches("[A-Za-z0-9_-]+");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void should_return_empty_when_no_cursor_is_sent(String encoded) {
        assertThat(CursorCodec.decode(encoded)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"not-base64!", "Zm9v", "MXwyfG5vdC1hLXV1aWQ", "YXxifGM"})
    void should_reject_tampered_cursors_with_400(String encoded) {
        assertThatThrownBy(() -> CursorCodec.decode(encoded))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Invalid cursor");
    }

    @Test
    void should_reject_a_cursor_with_extra_parts() {
        String raw = "1|2|" + UUID.randomUUID() + "|extra";
        String encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> CursorCodec.decode(encoded)).isInstanceOf(BadRequestException.class);
    }

    // well formed, but PostgreSQL cannot compare with such dates: without this check the query fails with a 500
    @ParameterizedTest
    @ValueSource(longs = {-31_557_014_167_219_200L, -62_135_596_801L, 253_402_300_800L, 31_556_889_864_403_199L})
    void should_reject_a_date_outside_years_1_to_9999(long epochSecond) {
        String encoded = CursorCodec.encode(new Cursor(Instant.ofEpochSecond(epochSecond), UUID.randomUUID()));

        assertThatThrownBy(() -> CursorCodec.decode(encoded))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Invalid cursor");
    }
}
