package com.xchallenge.users.application;

import java.util.UUID;

/** What login needs to check a password (research R1). The hash never leaves the auth module. */
public record UserCredentials(UUID id, String passwordHash) {

    @Override
    public String toString() {
        return "UserCredentials[id=" + id + ", passwordHash=***]";
    }
}
