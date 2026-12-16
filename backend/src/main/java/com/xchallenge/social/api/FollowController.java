package com.xchallenge.social.api;

import com.xchallenge.shared.error.UnauthorizedException;
import com.xchallenge.shared.web.Viewer;
import com.xchallenge.social.application.FollowService;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Follows (contract tag social). The follower is always the {@link Viewer}; the request cannot name another one. */
@RestController
@RequestMapping("/api/v1/users/{username}")
public class FollowController {

    private final FollowService followService;

    public FollowController(FollowService followService) {
        this.followService = followService;
    }

    @PostMapping("/follow")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void follow(Viewer viewer, @PathVariable String username) {
        followService.follow(requireUser(viewer), username);
    }

    @DeleteMapping("/follow")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unfollow(Viewer viewer, @PathVariable String username) {
        followService.unfollow(requireUser(viewer), username);
    }

    /** {@code SecurityConfig} already rejects anonymous writes; this fails closed if it ever did not (R4). */
    private static UUID requireUser(Viewer viewer) {
        return viewer.userId().orElseThrow(() -> new UnauthorizedException("Authentication required"));
    }
}
