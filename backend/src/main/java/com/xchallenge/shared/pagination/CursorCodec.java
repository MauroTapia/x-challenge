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

    /** Years 1970 to 9999. Outside PostgreSQL's range a forged date would break the query with a 500. */
    private static final long MAX_EPOCH_SECOND =
            Instant.parse("9999-12-31T23:59:59Z").getEpochSecond();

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
            if (epochSecond < 0 || epochSecond > MAX_EPOCH_SECOND) {
                throw invalid();
            }
            int nanos = Integer.parseInt(parts[1]);
            Instant createdAt = Instant.ofEpochSecond(epochSecond, nanos);
            return Optional.of(new Cursor(createdAt, UUID.fromString(parts[2])));
        } catch (IllegalArgumentException | java.time.DateTimeException e) {
            throw invalid();
        }
    }

    private static BadRequestException invalid() {
        return new BadRequestException("Invalid cursor");
    }
}
