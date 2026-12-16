package com.xchallenge.timeline.application;

import com.xchallenge.shared.error.BadRequestException;
import com.xchallenge.shared.error.UnauthorizedException;
import com.xchallenge.shared.pagination.Cursor;
import com.xchallenge.shared.pagination.CursorCodec;
import com.xchallenge.shared.pagination.CursorPage;
import com.xchallenge.shared.pagination.PageLimit;
import com.xchallenge.shared.web.Viewer;
import com.xchallenge.timeline.domain.TimelineTweet;
import com.xchallenge.timeline.infrastructure.TimelineRepository;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads the home timeline of whoever is signed in. */
@Service
public class TimelineService {

    private final TimelineRepository timeline;

    public TimelineService(TimelineRepository timeline) {
        this.timeline = timeline;
    }

    /**
     * Whose timeline it is comes from the session, never from the request (FR-008).
     *
     * @param cursor {@code nextCursor} of the previous page; {@code null} for the first one
     * @param limit tweets per page, 1 to 50; {@code null} for 20
     * @throws BadRequestException if the cursor or the limit is invalid
     * @throws UnauthorizedException if the viewer is anonymous
     */
    @Transactional(readOnly = true)
    public CursorPage<TimelineTweet> homeTimeline(Viewer viewer, String cursor, Integer limit) {
        UUID reader = viewer.userId().orElseThrow(() -> new UnauthorizedException("Authentication required"));
        int size = PageLimit.resolve(limit);
        List<TimelineTweet> rows = timeline.findTimeline(reader, CursorCodec.decode(cursor), size + 1);
        return CursorPage.of(rows, size, tweet -> new Cursor(tweet.createdAt(), tweet.id()), Function.identity());
    }
}
