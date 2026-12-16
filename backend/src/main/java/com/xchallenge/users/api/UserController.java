package com.xchallenge.users.api;

import com.xchallenge.shared.pagination.CursorPage;
import com.xchallenge.shared.web.Viewer;
import com.xchallenge.users.application.UserAccount;
import com.xchallenge.users.application.UserProfileService;
import com.xchallenge.users.application.UserSearchService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code /api/v1/users} (contract tag users). Tweets and follows of a user belong to other modules.
 *
 * <p>{@code @Validated} makes an invalid query parameter answer with {@code errors[]}, like an invalid body (research
 * R5).
 */
@Validated
@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final UserProfileService profiles;
    private final UserSearchService search;

    public UserController(UserProfileService profiles, UserSearchService search) {
        this.profiles = profiles;
        this.search = search;
    }

    /** Public. The length is a pattern for the reasons in {@link UpdateProfileRequest} (D8). */
    @GetMapping
    public CursorPage<UserSummaryResponse> searchUsers(
            @RequestParam @NotBlank @Pattern(regexp = "[^\\x00]{0,50}", message = "must have at most 50 characters")
                    String q,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) Integer limit) {
        CursorPage<UserAccount> page = search.search(q, cursor, limit);
        return new CursorPage<>(
                page.items().stream().map(UserSummaryResponse::of).toList(), page.nextCursor());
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
