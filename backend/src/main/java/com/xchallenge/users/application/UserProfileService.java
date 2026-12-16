package com.xchallenge.users.application;

import com.xchallenge.shared.error.BadRequestException;
import com.xchallenge.shared.error.NotFoundException;
import com.xchallenge.shared.error.UnauthorizedException;
import com.xchallenge.users.domain.UserProfile;
import com.xchallenge.users.infrastructure.UserQueries;
import com.xchallenge.users.infrastructure.UserRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Profiles as the API shows them. */
@Service
public class UserProfileService {

    static final String NOT_FOUND = "User not found";
    static final String NO_ACCOUNT = "Sign in again";
    static final String NOTHING_TO_UPDATE = "Send displayName, bio or both";

    private final UserRepository users;
    private final UserQueries queries;

    public UserProfileService(UserRepository users, UserQueries queries) {
        this.users = users;
        this.queries = queries;
    }

    /**
     * @param viewerId who is looking, empty for a visitor
     * @throws NotFoundException when no account has that username
     */
    @Transactional(readOnly = true)
    public UserProfile profileOf(String username, Optional<UUID> viewerId) {
        return queries.findProfileByUsername(username, viewerId).orElseThrow(() -> new NotFoundException(NOT_FOUND));
    }

    /**
     * @param viewerId the user of the access token
     * @throws UnauthorizedException without one, or when the account no longer exists (D9)
     */
    @Transactional(readOnly = true)
    public UserProfile ownProfile(Optional<UUID> viewerId) {
        return viewerId.flatMap(queries::findProfileById).orElseThrow(() -> new UnauthorizedException(NO_ACCOUNT));
    }

    /**
     * Changes the fields that are not null. The only account it can touch is the viewer's: there is no other id to pass
     * (D10).
     *
     * @throws BadRequestException when both fields are null (D5)
     * @throws UnauthorizedException as {@link #ownProfile}
     */
    @Transactional
    public UserProfile updateOwnProfile(Optional<UUID> viewerId, String displayName, String bio) {
        UUID id = viewerId.orElseThrow(() -> new UnauthorizedException(NO_ACCOUNT));
        if (displayName == null && bio == null) {
            throw new BadRequestException(NOTHING_TO_UPDATE);
        }
        users.updateProfile(id, displayName, bio);
        return ownProfile(viewerId);
    }
}
