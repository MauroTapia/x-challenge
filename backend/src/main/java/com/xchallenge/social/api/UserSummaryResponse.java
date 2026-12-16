package com.xchallenge.social.api;

import com.xchallenge.users.application.UserAccount;
import java.util.UUID;

/** One item of a followers or following list (contract {@code UserSummary}). */
public record UserSummaryResponse(UUID id, String username, String displayName) {

    static UserSummaryResponse of(UserAccount account) {
        return new UserSummaryResponse(account.id(), account.username(), account.displayName());
    }
}
