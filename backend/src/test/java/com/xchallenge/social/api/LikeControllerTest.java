package com.xchallenge.social.api;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import com.xchallenge.shared.error.UnauthorizedException;
import com.xchallenge.shared.web.Viewer;
import com.xchallenge.social.application.LikeService;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** FR-007: a write without a user fails closed, even if the security chain let it through. */
class LikeControllerTest {

    private final LikeService service = mock(LikeService.class);
    private final LikeController controller = new LikeController(service);

    @Test
    void should_reject_an_anonymous_like_or_unlike() {
        assertThatThrownBy(() -> controller.like(Viewer.anonymous(), UUID.randomUUID()))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> controller.unlike(Viewer.anonymous(), UUID.randomUUID()))
                .isInstanceOf(UnauthorizedException.class);
        verifyNoInteractions(service);
    }
}
