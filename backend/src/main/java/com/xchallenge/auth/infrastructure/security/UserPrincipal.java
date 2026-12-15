package com.xchallenge.auth.infrastructure.security;

import java.util.UUID;

/** The authenticated user of a request, as the access token names it ({@code sub}). */
public record UserPrincipal(UUID userId) {}
