package com.xchallenge.timeline.application;

import com.xchallenge.shared.error.UnauthorizedException;
import com.xchallenge.shared.pagination.CursorPage;
import com.xchallenge.shared.pagination.PageLimit;
import com.xchallenge.shared.web.Viewer;
import com.xchallenge.timeline.domain.TimelineTweet;
import com.xchallenge.timeline.infrastructure.TimelineRepository;
import java.util.UUID;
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
     * @throws UnauthorizedException if the viewer is anonymous
     */
    @Transactional(readOnly = true)
    public CursorPage<TimelineTweet> homeTimeline(Viewer viewer) {
        UUID reader = viewer.userId().orElseThrow(() -> new UnauthorizedException("Authentication required"));
        return new CursorPage<>(timeline.findTimeline(reader, PageLimit.DEFAULT), null);
    }
}
