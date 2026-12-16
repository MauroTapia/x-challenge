package com.xchallenge.social.api;

import com.xchallenge.shared.error.UnauthorizedException;
import com.xchallenge.shared.web.Viewer;
import com.xchallenge.social.application.LikeService;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Likes (contract tag social). The like is always the {@link Viewer}'s; the request cannot name another user. */
@RestController
@RequestMapping("/api/v1/tweets/{id}/like")
public class LikeController {

    private final LikeService likeService;

    public LikeController(LikeService likeService) {
        this.likeService = likeService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void like(Viewer viewer, @PathVariable UUID id) {
        likeService.like(requireUser(viewer), id);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unlike(Viewer viewer, @PathVariable UUID id) {
        likeService.unlike(requireUser(viewer), id);
    }

    /** {@code SecurityConfig} already rejects anonymous writes; this fails closed if it ever did not (R4). */
    private static UUID requireUser(Viewer viewer) {
        return viewer.userId().orElseThrow(() -> new UnauthorizedException("Authentication required"));
    }
}
