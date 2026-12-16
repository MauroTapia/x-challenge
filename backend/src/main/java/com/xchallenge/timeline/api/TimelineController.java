package com.xchallenge.timeline.api;

import com.xchallenge.shared.pagination.CursorPage;
import com.xchallenge.shared.web.Viewer;
import com.xchallenge.timeline.application.TimelineService;
import com.xchallenge.timeline.domain.TimelineTweet;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/timeline")
public class TimelineController {

    private final TimelineService timeline;

    public TimelineController(TimelineService timeline) {
        this.timeline = timeline;
    }

    @GetMapping
    CursorPage<TimelineTweetResponse> getTimeline(
            Viewer viewer,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) Integer limit) {
        CursorPage<TimelineTweet> page = timeline.homeTimeline(viewer, cursor, limit);
        return new CursorPage<>(
                page.items().stream().map(TimelineTweetResponse::from).toList(), page.nextCursor());
    }
}
