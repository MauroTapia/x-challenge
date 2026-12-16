package com.xchallenge.users.api;

import com.xchallenge.shared.web.Viewer;
import com.xchallenge.users.application.UserProfileService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** {@code /api/v1/users} (contract tag users). Tweets and follows of a user belong to other modules. */
@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final UserProfileService profiles;

    public UserController(UserProfileService profiles) {
        this.profiles = profiles;
    }

    /** The profile of the access token's user; 401 without one (SecurityConfig) or if the account is gone (D9). */
    @GetMapping("/me")
    public UserProfileResponse getMe(Viewer viewer) {
        return UserProfileResponse.of(profiles.ownProfile(viewer.userId()));
    }

    /** Edits the access token's user and no other: the body carries no id (D10). */
    @PatchMapping("/me")
    public UserProfileResponse updateMe(@Valid @RequestBody UpdateProfileRequest request, Viewer viewer) {
        return UserProfileResponse.of(profiles.updateOwnProfile(viewer.userId(), request.displayName(), request.bio()));
    }

    /** Public; 404 also for a username that could never exist (D12). */
    @GetMapping("/{username}")
    public UserProfileResponse getUser(@PathVariable String username, Viewer viewer) {
        return UserProfileResponse.of(profiles.profileOf(username, viewer.userId()));
    }
}
