package com.xchallenge.auth.api;

import com.xchallenge.users.application.UserAccount;
import java.util.UUID;

/** Body of register, login and refresh (contract {@code AuthResponse}; {@code user} is a UserSummary, Q19). */
public record AuthResponse(String accessToken, String tokenType, long expiresIn, User user) {

    public record User(UUID id, String username, String displayName) {

        static User of(UserAccount account) {
            return new User(account.id(), account.username(), account.displayName());
        }
    }

    static AuthResponse bearer(String accessToken, long expiresIn, UserAccount account) {
        return new AuthResponse(accessToken, "Bearer", expiresIn, User.of(account));
    }

    @Override
    public String toString() {
        return "AuthResponse[accessToken=***, expiresIn=" + expiresIn + ", user=" + user + "]";
    }
}
