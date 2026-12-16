package com.xchallenge.timeline.application;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import com.xchallenge.shared.error.UnauthorizedException;
import com.xchallenge.shared.web.Viewer;
import com.xchallenge.timeline.infrastructure.TimelineRepository;
import org.junit.jupiter.api.Test;

class TimelineServiceTest {

    private final TimelineRepository repository = mock(TimelineRepository.class);
    private final TimelineService service = new TimelineService(repository);

    /** SecurityConfig already rejects it; the service does not rely on the route configuration (D7). */
    @Test
    void should_reject_an_anonymous_viewer_without_reading_anything() {
        assertThatThrownBy(() -> service.homeTimeline(Viewer.anonymous(), null, null))
                .isInstanceOf(UnauthorizedException.class);

        verifyNoInteractions(repository);
    }
}
