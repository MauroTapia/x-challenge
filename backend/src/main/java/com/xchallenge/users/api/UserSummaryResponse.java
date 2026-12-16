package com.xchallenge.users.api;

import com.xchallenge.users.application.UserAccount;
import java.util.UUID;

/** Contract {@code UserSummary}. */
public record UserSummaryResponse(UUID id, String username, String displayName) {

    static UserSummaryResponse of(UserAccount account) {
        return new UserSummaryResponse(account.id(), account.username(), account.displayName());
    }
}
