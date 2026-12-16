package com.xchallenge.social.api;

import com.xchallenge.shared.error.UnauthorizedException;
import com.xchallenge.shared.pagination.CursorPage;
import com.xchallenge.shared.web.Viewer;
import com.xchallenge.social.application.FollowService;
import com.xchallenge.users.application.UserAccount;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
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

    /** Public (D6): the list is the same for every viewer. */
    @GetMapping("/followers")
    public CursorPage<UserSummaryResponse> followers(
            @PathVariable String username,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) Integer limit) {
        return toResponse(followService.followers(username, cursor, limit));
    }

    /** Public (D6): the list is the same for every viewer. */
    @GetMapping("/following")
    public CursorPage<UserSummaryResponse> following(
            @PathVariable String username,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) Integer limit) {
        return toResponse(followService.following(username, cursor, limit));
    }

    private static CursorPage<UserSummaryResponse> toResponse(CursorPage<UserAccount> page) {
        return new CursorPage<>(
                page.items().stream().map(UserSummaryResponse::of).toList(), page.nextCursor());
    }

    /** {@code SecurityConfig} already rejects anonymous writes; this fails closed if it ever did not (R4). */
    private static UUID requireUser(Viewer viewer) {
        return viewer.userId().orElseThrow(() -> new UnauthorizedException("Authentication required"));
    }
}
