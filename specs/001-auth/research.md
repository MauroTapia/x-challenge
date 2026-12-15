# Research — 001-auth

Product decisions are in [decisions.md](./decisions.md) (Q1–Q23) and are not reopened here. This file resolves
the remaining **technical** unknowns of the plan. Format: Decision · Rationale · Alternatives.

## R1 — How `auth` reaches `User` without breaking module boundaries

- **Decision:** `User` (entity) lives in `users/domain`, `UserRepository` (Spring Data) in
  `users/infrastructure`, both created by this lane (docs/orca-lanes.md). `auth` talks to them only through a
  new `users/application/UserAccountService` that returns records, never the entity:
  `UserAccount(id, username, displayName)` and `UserCredentials(id, passwordHash)`. `auth` hashes the password
  and passes the hash; `users` never sees the raw password.
- **Rationale:** Rule III forbids importing another module's `domain`/`infrastructure`; X.1 keeps
  repositories as Spring Data in `infrastructure`. Keeping BCrypt in `auth` keeps password handling in one
  reviewed place (IV).
- **Alternatives:** `auth` owning `User` (then 002 would import `auth.domain`, worse); a shared `UserPort` in
  `shared` (shared must not know feature entities).

## R2 — Registration race and the field-level 409 (Q22)

- **Decision:** `UserAccountService.register` checks `existsByEmailIgnoreCase` / `existsByUsernameIgnoreCase`
  first and throws `ConflictException` with the clashing fields; then `saveAndFlush` inside a `try` that maps
  `DataIntegrityViolationException` by constraint name (`users_email_lower_uk`, `users_username_lower_uk`) to
  the same exception. `ConflictException` gains an optional `List<FieldError>`; `GlobalExceptionHandler` adds
  `errors` when present (small separate commit: the handler is a shared file).
- **Rationale:** the pre-check gives both fields in the common case; the constraint mapping covers the race
  with an identical response. The catch fully handles the error (V.8).
- **Alternatives:** only the constraint mapping (Postgres reports one violation at a time, so "both taken"
  could not be reported); `INSERT … ON CONFLICT` (loses which field clashed).

## R3 — Access token (Q8)

- **Decision:** jjwt 0.12.6 (already in the pom), HS256, key = UTF-8 bytes of `JWT_SECRET`; a
  `@ConfigurationProperties` record `AuthProperties` (`app.auth.*`) validated at start-up: secret ≥ 32 bytes,
  else the context fails with a clear message. Claims `sub`, `iat`, `exp`, `iss=x-challenge`; parser with
  `requireIssuer` and `clockSkewSeconds(30)`. Issue/verify use the injected `Clock` (X.4; jjwt accepts a
  custom clock).
- **Rationale:** UTF-8 bytes (not Base64) keep `cp .env.example .env` working with any long string; jjwt itself
  refuses keys < 256 bits, the explicit check gives a readable message. `app.jwt.*` in `application.yml` moves
  to `app.auth.*` together with the new cookie flag.
- **Alternatives:** Spring Security OAuth2 Resource Server + Nimbus (more config for an HS256 token we issue
  ourselves); Base64-decoded secret (breaks the dev default, which is not Base64).

## R4 — Refresh token generation and storage

- **Decision:** 32 bytes from `SecureRandom`, Base64url without padding (43 chars) in the cookie;
  stored as SHA-256 hex (64 chars, column already exists). Lookup by hash.
- **Rationale:** 256 bits of entropy makes a slow hash unnecessary; SHA-256 allows an indexed lookup.
- **Alternatives:** BCrypt of the token (no indexed lookup); JWT as refresh token (not revocable without a
  table anyway).

## R5 — Atomic rotation and the four outcomes (Q14, Q23)

- **Decision:** in one `@Transactional` method of `RefreshTokenService.rotate(raw)`:
  1. `UPDATE refresh_tokens SET revoked_at = :now, revoked_reason = 'ROTATED' WHERE token_hash = :h AND
     revoked_at IS NULL AND expires_at > :now` (Spring Data `@Modifying` query).
  2. If 1 row: insert the new token with the same `family_id`, `expires_at = now + 7d`; issue access token.
  3. If 0 rows: `SELECT` by hash to classify: missing → 401; not revoked but expired → 401; revoked with
     `ROTATED` → `UPDATE … SET revoked_at = :now, revoked_reason = 'REUSE' WHERE family_id = :f AND revoked_at IS
     NULL`, WARN, 401; revoked with `LOGOUT`/`REUSE` → 401, no log above DEBUG.
  The family revocation in step 3 must commit even though the call ends in 401: the service returns a result
  type (`RotationResult.Rotated | Rejected`) and the controller throws `UnauthorizedException`
  (`shared/error`, V.3) **after** the transaction commits, instead of throwing inside it.
- **Rationale:** Postgres row lock on the conditional `UPDATE` makes exactly one of two concurrent rotations win
  (FR-011). Throwing inside the transaction would roll back the reuse revocation.
- **Alternatives:** `SELECT … FOR UPDATE` then update (two statements, same result, more code); optimistic
  `@Version` (needs a column).

## R6 — Optional auth on public routes (Q3, Q4)

- **Decision:** `JwtAuthenticationFilter` (`auth/infrastructure/security`, `OncePerRequestFilter`, before
  `UsernamePasswordAuthenticationFilter`):
  - no `Authorization` header → continue anonymous;
  - `Bearer` valid → `SecurityContext` holds a `UserPrincipal(UUID)`;
  - header present but malformed/invalid/expired → `ProblemSecurityHandlers.commence(...)` → 401 Problem,
    chain stops. Applies to public routes too.
  - The filter skips `/api/v1/auth/**`: none of those operations use the bearer after Q2, and a stale token
    sent with login must not block it. (Technical consequence of Q2/Q3, flagged for review.)
  `shared/web/Viewer` is a record `Viewer(Optional<UUID> userId)` with `anonymous()` / `isAnonymous()`;
  `ViewerArgumentResolver` (auth) reads the `SecurityContext` and is registered by an auth `WebMvcConfigurer`.
  ArchUnit: no class outside `com.xchallenge.auth..` depends on `org.springframework.security..`.
- **Rationale:** keeps every other module free of Spring Security (FR-017).
- **Alternatives:** `@AuthenticationPrincipal` in controllers of every module (couples them to Spring
  Security).

## R7 — Public allowlist in `SecurityConfig`

- **Decision:** add `GET /api/v1/tweets/*` (getTweet, public in the contract but missing today) next to the
  existing `GET /users`, `/users/**`; `POST /auth/logout` becomes `permitAll` (authenticated by cookie, not
  bearer). CORS: `allowedHeaders` adds `X-Request-Id`; `exposedHeaders` = `X-Request-Id`, `Location`.
- **Rationale:** the contract is the source of truth; logout must work with an expired access token (Q2).

## R8 — Login timing (Q5)

- **Decision:** a constant `DUMMY_HASH` (BCrypt of a random string, computed once at start-up with the same
  encoder) is checked with `passwordEncoder.matches` when the email is unknown.
- **Rationale:** same cost factor → comparable time. A test asserts both failure bodies are equal except
  `requestId`; timing is not asserted in CI (flaky), only reviewed.

## R9 — Password byte limit (Q6)

- **Decision:** custom Bean Validation constraint `@MaxUtf8Bytes(72)` on `RegisterRequest.password`, next to
  `@Size(min = 8)`; error `field=password`. Lives in `auth/api`.
- **Alternatives:** check in the service (would answer outside the `errors[]` format of validation 400s).

## R10 — Cookie (Q2, Q10)

- **Decision:** built with `ResponseCookie`: `refresh_token`, `HttpOnly`, `SameSite=Strict`,
  `Path=/api/v1/auth`, `Secure` from `app.auth.cookie-secure` (`COOKIE_SECURE`, default `true`),
  `Max-Age` = refresh TTL; logout sends the same cookie with `Max-Age=0`. Read with `@CookieValue(required =
  false)`.

## R11 — XI.5 log test (Q12, Q21)

- **Decision:** `AuthLoggingIT` with `@SpringBootTest(properties = {"logging.level.org.springframework.web=DEBUG",
  "logging.level.org.springframework.security=DEBUG", "logging.level.com.xchallenge=DEBUG"})` and
  `OutputCaptureExtension`; runs register → login → refresh → logout with a distinctive email/password and
  asserts the captured output contains none of: password, email, access token, raw refresh token, `Bearer
  <token>`, `refresh_token=`. Also `CommonsRequestLoggingFilter` is **not** enabled.
- **Rationale:** at INFO the test would pass vacuously.

## R12 — Frontend refresh coordination (XIII.4, Q1, Q13, Q15, Q16, Q23)

- **Decision:** `src/api/session/`:
  - `withAuthLock.ts`: `withAuthLock(fn)` = `navigator.locks.request('auth-refresh', fn)` when available,
    otherwise an in-tab mutex plus one `console.warn`.
  - `refreshCoordinator.ts`: `refreshOnce()` keeps one in-flight promise per tab, run inside `withAuthLock`.
  - `logout.ts`: `logout()` also runs inside `withAuthLock`, then broadcasts.
  - `authMiddleware` (openapi-fetch `Middleware`): `onRequest` sets `X-Request-Id: crypto.randomUUID()`,
    sets the bearer only for non-`/auth/*` paths, and stores `request.clone()` in a `WeakMap<Request,
    Request>`; `onResponse` on 401 with a bearer and a non-`/auth/*` path awaits `refreshOnce()` and replays the
    stored clone once with the new token (marked by a header-free `WeakSet` so it is not retried again).
  - Refresh outcome: 200 → `tokenStore.set`; 401 → `session.clear()` + navigate to
    `/login?next=<safeNext(path)>`; network/5xx → rethrow, session kept.
  - `broadcast.ts`: `BroadcastChannel('auth')`, message `{type: 'logout'}`; receiving tabs clear the session.
  - `safeNext.ts`: accepts only `^/(?!/)` and no `\`; else `/`.
  - `AuthProvider` (`src/auth`): status `loading | authenticated | anonymous`; start-up refresh;
    `ProtectedRoute` shows a loader while `loading`.
- **Two-tab test:** Vitest with a fake `LockManager` shared by two coordinator instances (two "tabs") and an
  MSW handler that keeps the server-side rotation state (current token, revoked set) and fails the test on
  reuse. Asserts: refreshes do not overlap, both succeed, zero reuse.
- **Alternatives:** TanStack Query `onError` hooks (do not cover mutations uniformly or replay requests);
  `localStorage` events for cross-tab (BroadcastChannel is simpler and does not persist anything).

## R13 — Migration (Q1, Q23)

- **Decision:** `V2026_12_15_1000__refresh_token_family.sql`: `family_id UUID NOT NULL`, `revoked_reason
  VARCHAR(16)` with `CHECK (revoked_reason IN ('ROTATED','LOGOUT','REUSE'))`, `CHECK ((revoked_at IS NULL) =
  (revoked_reason IS NULL))`, index on `family_id`. No default for `family_id`: the table is empty on every
  environment (no auth code has shipped).
- **Rationale:** rule VIII (new file, never edit the merged one). Reviewed line by line (IV).
