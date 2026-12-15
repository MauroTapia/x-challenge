package com.xchallenge.users.application;

import java.util.UUID;

/** Public view of an account for other modules (research R1). */
public record UserAccount(UUID id, String username, String displayName) {}
