package com.xchallenge.auth.api;

import com.xchallenge.auth.application.AuthResult;
import com.xchallenge.auth.application.AuthService;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** {@code /api/v1/auth}: maps HTTP to {@link AuthService} and sets the refresh cookie (contract tag auth). */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;
    private final RefreshCookies refreshCookies;

    public AuthController(AuthService authService, RefreshCookies refreshCookies) {
        this.authService = authService;
        this.refreshCookies = refreshCookies;
    }

    /** 201 + {@code Location} of the public profile + refresh cookie (XII.1). */
    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        AuthResult result =
                authService.register(request.email(), request.password(), request.username(), request.displayName());
        return ResponseEntity.created(
                        URI.create("/api/v1/users/" + result.user().username()))
                .header(
                        HttpHeaders.SET_COOKIE,
                        refreshCookies.issue(result.refreshToken()).toString())
                .body(AuthResponse.bearer(result.accessToken(), result.expiresInSeconds(), result.user()));
    }
}
