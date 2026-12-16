package com.xchallenge.users.application;

import com.xchallenge.shared.error.NotFoundException;
import com.xchallenge.users.domain.UserProfile;
import com.xchallenge.users.infrastructure.UserQueries;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Profiles as the API shows them. */
@Service
public class UserProfileService {

    static final String NOT_FOUND = "User not found";

    private final UserQueries queries;

    public UserProfileService(UserQueries queries) {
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
}
