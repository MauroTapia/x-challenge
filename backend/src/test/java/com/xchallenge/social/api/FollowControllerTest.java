package com.xchallenge.social.api;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import com.xchallenge.shared.error.UnauthorizedException;
import com.xchallenge.shared.web.Viewer;
import com.xchallenge.social.application.FollowService;
import org.junit.jupiter.api.Test;

/** FR-007: a write without a user fails closed, even if the security chain let it through. */
class FollowControllerTest {

    private final FollowService service = mock(FollowService.class);
    private final FollowController controller = new FollowController(service);

    @Test
    void should_reject_an_anonymous_follow_or_unfollow() {
        assertThatThrownBy(() -> controller.follow(Viewer.anonymous(), "grace"))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> controller.unfollow(Viewer.anonymous(), "grace"))
                .isInstanceOf(UnauthorizedException.class);
        verifyNoInteractions(service);
    }
}
