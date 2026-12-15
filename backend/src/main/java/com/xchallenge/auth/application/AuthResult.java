package com.xchallenge.auth.application;

import com.xchallenge.users.application.UserAccount;

/** A new session: the access token for the body and the raw refresh token for the cookie. */
public record AuthResult(String accessToken, long expiresInSeconds, String refreshToken, UserAccount user) {

    @Override
    public String toString() {
        return "AuthResult[accessToken=***, expiresInSeconds=" + expiresInSeconds + ", refreshToken=***, user=" + user
                + "]";
    }
}
