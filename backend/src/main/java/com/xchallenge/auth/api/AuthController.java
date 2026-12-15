package com.xchallenge.auth.api;

import com.xchallenge.auth.application.AuthResult;
import com.xchallenge.auth.application.AuthService;
import com.xchallenge.auth.application.RefreshTokenService;
import com.xchallenge.shared.error.UnauthorizedException;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** {@code /api/v1/auth}: maps HTTP to {@link AuthService} and sets the refresh cookie (contract tag auth). */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    static final String SESSION_EXPIRED = "Session expired or revoked; sign in again";

    private final AuthService authService;
    private final RefreshCookies refreshCookies;

    private final RefreshTokenService refreshTokens;

    public AuthController(AuthService authService, RefreshTokenService refreshTokens, RefreshCookies refreshCookies) {
        this.authService = authService;
        this.refreshCookies = refreshCookies;
        this.refreshTokens = refreshTokens;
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

    /** 200 + refresh cookie; 401 "Invalid email or password" for unknown email or wrong password. */
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        AuthResult result = authService.login(request.email(), request.password());
        return ResponseEntity.ok()
                .header(
                        HttpHeaders.SET_COOKIE,
                        refreshCookies.issue(result.refreshToken()).toString())
                .body(AuthResponse.bearer(result.accessToken(), result.expiresInSeconds(), result.user()));
    }

    /**
     * 200 + rotated cookie, or 401 for a missing, unknown, expired, revoked or reused token. The 401 is thrown
     * here, after the service's transaction has committed (research R5), and clears the cookie, which can never
     * work again (Q24); the header set on the servlet response survives the exception handler.
     */
    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(
            @CookieValue(name = RefreshCookies.NAME, required = false) String refreshToken,
            HttpServletResponse servletResponse) {
        AuthResult result = authService.refresh(refreshToken).orElseThrow(() -> {
            servletResponse.addHeader(
                    HttpHeaders.SET_COOKIE, refreshCookies.clear().toString());
            return new UnauthorizedException(SESSION_EXPIRED);
        });
        return ResponseEntity.ok()
                .header(
                        HttpHeaders.SET_COOKIE,
                        refreshCookies.issue(result.refreshToken()).toString())
                .body(AuthResponse.bearer(result.accessToken(), result.expiresInSeconds(), result.user()));
    }

    /** Always 204 with the cookie cleared, with or without a cookie (Q2, XII.5). */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@CookieValue(name = RefreshCookies.NAME, required = false) String refreshToken) {
        refreshTokens.logout(refreshToken);
        ResponseCookie cleared = refreshCookies.clear();
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cleared.toString())
                .build();
    }
}
