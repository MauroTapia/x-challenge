package com.xchallenge.shared.pagination;

import com.xchallenge.shared.error.BadRequestException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

/** Encodes a {@link Cursor} as an opaque URL-safe string and back. */
public final class CursorCodec {

    private static final String SEPARATOR = "|";

    /** Years 1 to 9999. PostgreSQL cannot hold every {@link Instant}; a date out of its range would end in a 500. */
    private static final Instant MIN = Instant.parse("0001-01-01T00:00:00Z");

    private static final Instant MAX = Instant.parse("9999-12-31T23:59:59.999999999Z");

    private CursorCodec() {}

    public static String encode(Cursor cursor) {
        String raw = cursor.createdAt().getEpochSecond()
                + SEPARATOR
                + cursor.createdAt().getNano()
                + SEPARATOR
                + cursor.id();
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    /** Empty when no cursor was sent (first page). Throws 400 when the cursor was tampered with. */
    public static Optional<Cursor> decode(String encoded) {
        if (encoded == null || encoded.isBlank()) {
            return Optional.empty();
        }
        try {
            String raw = new String(Base64.getUrlDecoder().decode(encoded), StandardCharsets.UTF_8);
            String[] parts = raw.split("\\|", -1);
            if (parts.length != 3) {
                throw invalid();
            }
            long epochSecond = Long.parseLong(parts[0]);
            int nanos = Integer.parseInt(parts[1]);
            Instant createdAt = Instant.ofEpochSecond(epochSecond, nanos);
            if (createdAt.isBefore(MIN) || createdAt.isAfter(MAX)) {
                throw invalid();
            }
            return Optional.of(new Cursor(createdAt, UUID.fromString(parts[2])));
        } catch (IllegalArgumentException | java.time.DateTimeException e) {
            throw invalid();
        }
    }

    private static BadRequestException invalid() {
        return new BadRequestException("Invalid cursor");
    }
}
