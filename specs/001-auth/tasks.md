---
description: "Tasks for 001-auth"
---

# Tasks: Authentication and minimal User

**Input**: `specs/001-auth/` — [plan.md](./plan.md), [spec.md](./spec.md), [decisions.md](./decisions.md),
[research.md](./research.md), [data-model.md](./data-model.md), [contracts/openapi-changes.md](./contracts/openapi-changes.md),
[quickstart.md](./quickstart.md)

**Tests**: REQUIRED. Constitution II: every acceptance scenario has a test, written first and seen failing.
Within each story, test tasks come before the code that makes them pass.

**Review**: Constitution IV: password/token handling, authorization and the migration are reviewed line by line
by the engineer. Tasks marked 🔍 stop for that review before their commit.

**Commits**: one Conventional Commit per task or small group, each one builds; `./mvnw verify` and `npm test`
green after each. Shared-file tasks (outside lane `001-auth`) are their own commits and are listed in the PR.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: can run in parallel (different files, no dependency on an incomplete task)
- **[Story]**: US1–US5 from spec.md
- Paths: `backend/src/main/java/com/xchallenge/…` is abbreviated `BE/…`, `backend/src/test/java/com/xchallenge/…`
  is `BT/…`, `frontend/src/…` is `FE/…`.

---

## Phase 1: Setup — contract first

**Purpose**: the contract changes land before any code (constitution I).

- [X] T001 Contract commit A in `contracts/openapi.yaml` per contracts/openapi-changes.md §A — Q2 (logout by refresh cookie, 204 only, `RefreshCookieCleared`), Q3 (optional bearer + 401 on `searchUsers`, `getUser`, `getUserTweets`, `getFollowers`, `getFollowing`, `getTweet`), Q19 (`AuthResponse.user` → `UserSummary`), Q22 (register 409 with `errors[]`); regenerate `frontend/src/api/schema.d.ts`; commit `feat(api): …`. Lands on `main` with the specs, before the implementation worktree opens
- [X] T002 Contract commit B in `contracts/openapi.yaml` per contracts/openapi-changes.md §B — Q10 (`RefreshCookie` with `Secure`/`Max-Age`, `COOKIE_SECURE` note), refresh 401 description, "`/auth/**` ignores `Authorization`" note (research.md R6), login 401 description (Q5), `RegisterRequest` field descriptions (Q6, Q7); regenerate `frontend/src/api/schema.d.ts`; commit `feat(api): …`
- [X] T003 [P] Rename `app.jwt.*` to `app.auth.*` and add `cookie-secure: ${COOKIE_SECURE:true}` in `backend/src/main/resources/application.yml`; in `.env.example` set a long `JWT_SECRET` commented "dev only, see README" and add `COOKIE_SECURE=true` with a comment on Safari/LAN (Q8, Q10, Q15)

---

## Phase 2: Foundational (blocks every story)

**⚠️ No user story starts before this phase is done.**

### Schema and entities 🔍

- [X] T004 Write `BT/users/infrastructure/UserRepositoryIT.java` (failing): case-insensitive `existsByEmailIgnoreCase`, `existsByUsernameIgnoreCase`, `findByEmailIgnoreCase`; insert reads back the id generated in the app with `@UuidGenerator` (data-model.md `User.id`)
- [X] T005 Write `BT/auth/infrastructure/RefreshTokenSchemaIT.java` (failing): inserting `revoked_at` without `revoked_reason` (and vice versa) violates the check; an unknown reason violates the values check
- [X] T006 🔍 Migration `backend/src/main/resources/db/migration/V2026_12_14_2230__refresh_token_family.sql` adding data-model.md `RefreshToken.familyId` and `RefreshToken.revokedReason` with both checks and the family index, exactly as listed in data-model.md "Migration"
- [X] T007 [P] 🔍 Entity `BE/users/domain/User.java` mapping data-model.md `User.id` (`@UuidGenerator`, generated in the app), `User.username`, `User.email`, `User.passwordHash`, `User.displayName`, `User.bio`, `User.createdAt`; factory `User.register(...)` applies the trim/lowercase of `User.email` and the trim of `User.displayName`; no Lombok, no setters for email/password
- [X] T008 [P] `BE/users/infrastructure/UserRepository.java` (Spring Data) with the three queries of T004
- [X] T009 [P] 🔍 Entity `BE/auth/domain/RefreshToken.java` + enum `BE/auth/domain/RevokedReason.java` mapping data-model.md `RefreshToken.id`, `RefreshToken.userId` (plain UUID), `RefreshToken.familyId`, `RefreshToken.tokenHash`, `RefreshToken.expiresAt`, `RefreshToken.revokedAt`, `RefreshToken.revokedReason` (`@Enumerated(STRING)`), `RefreshToken.createdAt`
- [X] T010 [P] `BE/auth/infrastructure/RefreshTokenRepository.java`: `findByTokenHash`, `@Modifying` conditional rotate update and family-revoke update per research.md R5 (queries only; logic in T046 and T052)

### Shared touches (separate commits, outside the lane)

- [X] T011 [P] `BE/shared/config/ClockConfig.java` exposing a UTC `Clock` bean (X.4) + `BT/shared/config/ClockConfigTest.java`
- [X] T012 [P] Test first in `BT/shared/error/GlobalExceptionHandlerTest.java` (409 with `errors[]` when present, without when absent), then `ConflictException(String, List<FieldError>)` in `BE/shared/error/ConflictException.java` and the 409 branch in `BE/shared/error/GlobalExceptionHandler.java` (research.md R2)
- [X] T013 Test first in `BT/shared/error/GlobalExceptionHandlerTest.java` (an `UnauthorizedException` becomes a 401 Problem with `detail` and `requestId`), then `BE/shared/error/UnauthorizedException.java` and its branch in `BE/shared/error/GlobalExceptionHandler.java` (constitution V.3); own commit. Lands on `main` with the specs, before the implementation worktree opens
- [X] T014 [P] `BE/shared/web/Viewer.java` record (`Optional<UUID> userId`, `anonymous()`, `isAnonymous()`) + `BT/shared/web/ViewerTest.java`

### Auth plumbing 🔍

- [X] T015 Test first `BT/auth/application/AuthPropertiesTest.java` (secret < 32 UTF-8 bytes fails start-up with a readable message; 32+ passes; TTLs bind), then `BE/auth/application/AuthProperties.java` `@ConfigurationProperties("app.auth")` `@Validated` record (research.md R3)
- [X] T016 🔍 Test first `BT/auth/infrastructure/security/JwtServiceTest.java` (issue/verify with fixed `Clock`; `sub`, `iat`, `exp`, `iss=x-challenge`; 30 s skew accepted, 31 s rejected; wrong issuer/signature/malformed rejected), then `BE/auth/infrastructure/security/JwtService.java` with jjwt (research.md R3)
- [X] T017 [P] 🔍 Test first `BT/auth/application/RefreshTokenGeneratorTest.java` (32 random bytes, Base64url 43 chars, SHA-256 hex 64 chars matches data-model.md `RefreshToken.tokenHash`), then `BE/auth/application/RefreshTokenGenerator.java` (research.md R4)
- [X] T018 [P] `BE/auth/api/RefreshCookies.java`: build set/clear `ResponseCookie` per research.md R10 using `AuthProperties.cookieSecure` and the refresh TTL + `BT/auth/api/RefreshCookiesTest.java` (attributes with `Secure` on and off; clear has `Max-Age=0`)

### Frontend plumbing

- [X] T019 [P] Test first `FE/api/session/withAuthLock.test.ts` (uses `navigator.locks.request('auth-refresh', …)` when present; otherwise in-tab mutex serialises two calls and `console.warn` fires once), then `FE/api/session/withAuthLock.ts` (research.md R12, Q15)
- [X] T020 [P] Test first `FE/api/client.test.ts` (every request carries a fresh `X-Request-Id` UUID; bearer added only on non-`/auth/*` paths), then update `authMiddleware` in `FE/api/client.ts` (XI.7, research.md R6)

- [X] T021 [P] Test first `FE/api/formatApiError.test.ts` (an `ApiError` with a Problem shows its `detail` or `title` plus "(id: <requestId>)"; without a Problem, a generic message and no id; a network `TypeError`, a generic connection message), then `FE/api/formatApiError.ts` (XI.7, FR-024); screens in `frontend-shell` use it

**Checkpoint**: schema, entities, shared types, JWT, cookies and the lock exist; `./mvnw verify` and `npm test` green.

---

## Phase 3: User Story 1 — Create an account (P1) 🎯 MVP

**Goal**: register signs the visitor in. **Independent test**: register, then call a protected operation with the
returned token; registering again with a clashing email/username gives 409 with the field(s).

### Tests (write first, see them fail)

- [X] T022 [P] [US1] `BT/auth/AuthRegisterIT.java`: 201 + `Location: /api/v1/users/{username}` + `Set-Cookie` + body `UserSummary` (Q19); email clash ignoring case/spaces → 409 `errors[{email}]`; username clash ignoring case → 409 `errors[{username}]`, original capitalisation kept; both → both fields; 30 three-byte characters (90 bytes) → 400 `password`; blank `displayName` → 400; all validated against the contract
- [X] T023 [P] [US1] `BT/auth/AuthRegisterRaceIT.java`: two concurrent registrations with the same email → one 201, one 409 with the same body shape (Q22)
- [X] T024 [P] [US1] `BT/auth/api/MaxUtf8BytesValidatorTest.java`: 72 ASCII bytes ok, 73 fail, 25 three-byte chars (75 bytes) fail
- [X] T025 [P] [US1] `BT/users/application/UserAccountServiceTest.java`: pre-check reports both fields; `DataIntegrityViolationException` on `users_email_lower_uk` / `users_username_lower_uk` maps to the same `ConflictException` (research.md R2)

### Implementation

- [X] T026 [P] [US1] `BE/auth/api/MaxUtf8Bytes.java` + `MaxUtf8BytesValidator.java` (research.md R9)
- [X] T027 [P] [US1] Records `BE/auth/api/RegisterRequest.java` (constraints from contract + `@MaxUtf8Bytes(72)` on password, narrowing data-model.md `User.passwordHash` input to ≤ 72 bytes) and `BE/auth/api/AuthResponse.java` (`user` = `UserSummary`-shaped record)
- [X] T028 [US1] 🔍 `BE/users/application/UserAccountService.java` + records `UserAccount`, `UserCredentials`: `register(...)` with pre-check and constraint mapping, `findCredentialsByEmail(...)`; writes data-model.md `User.email` normalised and `User.createdAt` from `Clock` (research.md R1, R2); `findCredentialsByEmail` is `@Transactional(readOnly = true)` (X.3)
- [X] T029 [US1] 🔍 `BE/auth/application/RefreshTokenService.java` — `issue(userId)` only: new family, data-model.md `RefreshToken.expiresAt` = now + TTL, stores `RefreshToken.tokenHash`, returns the raw token
- [X] T030 [US1] 🔍 `BE/auth/application/AuthService.java` — `register(...)`: BCrypt hash, `UserAccountService.register`, access token, refresh token; INFO `user registered userId=…` (Q21); ≤ 5 constructor dependencies (X.2)
- [X] T031 [US1] `BE/auth/api/AuthController.java` — `POST /api/v1/auth/register`: 201, `Location`, refresh cookie via `RefreshCookies`, body `AuthResponse`

**Checkpoint**: US1 tests green; the account exists and the token works on a protected path.

---

## Phase 4: User Story 2 — Sign in and sign out (P1)

**Goal**: login and idempotent logout of the current session only. **Independent test**: login → protected call →
logout twice (204 both) → refresh with that cookie fails; a second device stays signed in.

### Tests

- [X] T032 [P] [US2] `BT/auth/AuthLoginIT.java`: email with any case/spaces logs in; unknown email and wrong password give identical status and body except `requestId` (Q5); login with a stale `Authorization` header still works (research.md R6)
- [X] T033 [P] [US2] `BT/auth/AuthLogoutIT.java`: 204 with empty body and cleared cookie; called twice → 204 (XII.5); without cookie → 204; without bearer and with an expired bearer → 204; after logout the family is `LOGOUT` (data-model.md `RefreshToken.revokedReason`) and refresh with it is 401; a second login's session still refreshes (Q9)
- [X] T034 [P] [US2] `FE/api/session/logout.test.ts`: client logout runs inside `withAuthLock`, clears `tokenStore`, posts `{type:'logout'}` on `BroadcastChannel('auth')`; (Q18, Q23)

- [X] T035 [P] [US2] `FE/api/session/broadcast.test.ts`: unit test of the `BroadcastChannel('auth')` listener — on `{type:'logout'}` it clears `tokenStore` and switches the session to anonymous immediately, with no reload and no network call; other message types are ignored (SC-008, Q18)

### Implementation

- [X] T036 [US2] 🔍 `AuthService.login(...)`: `findCredentialsByEmail`, BCrypt match, dummy-hash match when the email is unknown (research.md R8); failure throws `UnauthorizedException` (`shared/error`) with "Invalid email or password"; INFO `login succeeded userId=…` / `login failed` without identifiers (Q21); `LoginRequest` record in `BE/auth/api/LoginRequest.java`
- [X] T037 [US2] 🔍 `RefreshTokenService.logout(raw)`: if the cookie's token exists, revoke every active token of its family with `LOGOUT`; never fails (Q2); INFO `logout userId=…`
- [X] T038 [US2] `AuthController`: `POST /auth/login` (200 + cookie) and `POST /auth/logout` (`@CookieValue(required=false)`, 204 + clear cookie)
- [X] T039 [US2] 🔍 `BE/auth/infrastructure/security/SecurityConfig.java`: `POST /auth/logout` permitAll; `GET /api/v1/tweets/*` public (research.md R7); CORS `allowedHeaders` + `X-Request-Id`, `exposedHeaders` `X-Request-Id`, `Location`. The `getTweet` and CORS items are not about login/logout; they live here so `SecurityConfig` is touched once before T056
- [X] T040 [US2] `FE/api/session/logout.ts` + `FE/api/session/broadcast.ts` (research.md R12)

**Checkpoint**: US1 + US2 green; register → login → logout works by API.

---

## Phase 5: User Story 3 — Stay signed in (P1)

**Goal**: silent renewal on reload and after 15 min; one shared refresh; replay once. **Independent test**: expire
the access token, fire 3 requests at once → 1 refresh, 3 successes.

### Tests

- [ ] T041 [P] [US3] `BT/auth/AuthRefreshIT.java` (happy path + no-side-effect cases): valid cookie → 200, new cookie, old token `ROTATED`, same family, new data-model.md `RefreshToken.expiresAt` = now + 7 d (sliding, Q9); unknown token → 401; expired token → 401 and not rotated (Q14)
- [X] T042 [P] [US3] `FE/api/session/safeNext.test.ts`: `/home` ok; `//evil.example`, `https://evil.example`, `/\\evil`, empty → `/` (Q17)
- [ ] T043 [P] [US3] `FE/api/session/refreshCoordinator.test.ts`: three concurrent 401s → one `/auth/refresh`, three replays, each once; replay 401 → no second refresh, session cleared; refresh 401 → session cleared + redirect to `/login?next=…`; refresh network error or 503 → session kept, original error surfaced with `requestId`, no redirect (Q16, Q17); requests without bearer or to `/auth/*` are not intercepted
- [ ] T044 [P] [US3] `FE/api/session/twoTabs.test.ts`: fake `LockManager` shared by two coordinator instances + MSW handler with server-side rotation state that fails on reuse → refreshes never overlap, both succeed, zero reuse (Q1)
- [ ] T064 [US2] Finish `BT/auth/AuthLogoutIT.java` once T047 exists (pending from Phase 4, engineer's call): refresh with the logged-out cookie → 401; after a second login, logging out the first session leaves the second one refreshing (Q9). Until then the test checks those states in the database
- [ ] T045 [P] [US3] `FE/auth/AuthProvider.test.tsx`: on mount status `loading` and `ProtectedRoute` shows a loader; refresh 200 → `authenticated`; 401 → `anonymous` and redirect to `/login` (Q13)

### Implementation

- [ ] T046 [US3] 🔍 `RefreshTokenService.rotate(raw)` returning `RotationResult` (`BE/auth/application/RotationResult.java`): conditional update; on 1 row issue the successor in the same family; on 0 rows classify missing/expired → `Rejected` (research.md R5; reuse branch in T052)
- [ ] T047 [US3] `AuthController` `POST /auth/refresh`: on `Rotated` 200 + new cookie; on `Rejected` throw `UnauthorizedException` (`shared/error`) **after** the service call returns (research.md R5)
- [X] T048 [US3] `FE/api/session/safeNext.ts`
- [ ] T049 [US3] `FE/api/session/refreshCoordinator.ts` (`refreshOnce()` inside `withAuthLock`) and the 401 handling with clone-and-replay in `FE/api/client.ts` (research.md R12)
- [ ] T050 [US3] `FE/auth/AuthProvider.tsx` + `FE/auth/useAuth.ts`; `FE/auth/ProtectedRoute.tsx` with loader; wire in `FE/App.tsx` and `FE/main.tsx` (replaces the `isAuthenticated` prop); handle the logout broadcast from T040; update `FE/App.test.tsx` and `FE/auth/ProtectedRoute.test.tsx`, which use that prop, to render through `AuthProvider`

**Checkpoint**: P1 stories complete — MVP of the feature.

---

## Phase 6: User Story 4 — Stolen credentials stop working (P2)

**Goal**: reuse of a rotated token revokes the whole family with a WARN; logout-revoked tokens are silent.
**Independent test**: rotate A→B, present A → 401, B no longer works, one WARN with ids and no secret.

### Tests

- [ ] T051 [P] [US4] `BT/auth/AuthRefreshReuseIT.java` (with `OutputCaptureExtension`): presenting a `ROTATED` token → 401, every family token `REUSE`, exactly one WARN `refresh token reuse detected userId=… familyId=…` without the token; presenting a `LOGOUT` or `REUSE` token → 401 and no WARN (Q23); two concurrent refreshes with the same token → exactly one 200 (Q14)

### Implementation

- [ ] T052 [US4] 🔍 Reuse branch in `RefreshTokenService.rotate`: `ROTATED` → family-revoke with `REUSE` + WARN, committed before the 401 (research.md R5); `LOGOUT`/`REUSE` → `Rejected` with no log above DEBUG

**Checkpoint**: refresh behaviour matches the table in data-model.md.

---

## Phase 7: User Story 5 — Public pages know who is looking (P2)

**Goal**: every request is anonymous, a user, or rejected; other modules get a `Viewer`. **Independent test**:
the same public request with no / valid / expired bearer → anonymous / user / 401.

### Tests

- [ ] T053 [P] [US5] `BT/auth/infrastructure/security/JwtAuthenticationFilterTest.java`: no header → anonymous; valid → principal; malformed/expired/wrong-signature → 401 Problem with `requestId`; `/api/v1/auth/**` skipped (research.md R6)
- [ ] T054 [P] [US5] `BT/auth/OptionalAuthIT.java`: on `GET /api/v1/users/{username}` (any status the contract allows for an unknown user) no bearer and valid bearer pass the filter, expired bearer → 401; those `/users/{username}` exchanges are contract-validated. A test-only controller under `src/test` echoes the resolved `Viewer` to prove anonymous vs user; it is not in the contract, so its calls skip `contract.matches()`
- [ ] T055 [P] [US5] ArchUnit rule in `BT/architecture/ArchitectureTest.java`: no class outside `com.xchallenge.auth..` depends on `org.springframework.security..` (Q4); see it fail on a planted class before committing

### Implementation

- [ ] T056 [US5] 🔍 `BE/auth/infrastructure/security/JwtAuthenticationFilter.java` + `UserPrincipal.java`, registered in `SecurityConfig` before `UsernamePasswordAuthenticationFilter`; invalid token → `ProblemSecurityHandlers.commence`
- [ ] T057 [US5] `BE/auth/infrastructure/security/ViewerArgumentResolver.java` + `AuthWebConfig.java` (`WebMvcConfigurer`) resolving `shared/web/Viewer`

**Checkpoint**: all five stories green.

---

## Phase 8: Polish & cross-cutting

- [ ] T058 `BT/auth/AuthLoggingIT.java` (XI.5): DEBUG on `org.springframework.web`, `org.springframework.security`, `com.xchallenge`; register → login → refresh → logout with distinctive values; captured output contains no password, email, access token, raw refresh token, `Bearer `+token, or `refresh_token=` value (research.md R11, Q12, Q21). See it fail first by temporarily logging the email in a scratch branch, not on this one
- [ ] T059 [P] MSW handlers for `/auth/*` with rotation state in `FE/test/handlers.ts`, shared by T043–T045
- [ ] T060 [P] README: generating a production `JWT_SECRET`, `COOKIE_SECURE=false` for Safari on localhost and LAN IP access, known risks (sliding session without cap, lost refresh response → re-login, no rate limit/lockout, 409 reveals taken email/username) (Q8, Q9, Q11, Q14, Q15)
- [ ] T061 Run quickstart.md (automated block + curl + browser steps, Safari with and without `COOKIE_SECURE`) and record results in the PR
- [ ] T062 `AI_WORKFLOW.md` entry for 001-auth: what was delegated, what the engineer changed in review (the 🔍 tasks), and the grill additions marked "(ingeniero)" in decisions.md
- [ ] T063 Definition of Done: `./mvnw verify` (coverage ≥ 85 %, ArchUnit, Spotless), `npm test`, `npm run lint`, `npm run format:check`, `npm run check:api`; PR lists the shared-file commits (T011–T014, T039) and the contract commits

---

## Dependencies & execution order

- **Phase 1 → Phase 2 → stories.** T001 before T002 (same file). T006 before T007/T009 (schema validation).
- **US1** needs Phase 2. **US2** needs US1 (an account to log into). **US3** backend needs US1 (a refresh token
  exists); its frontend needs T019/T020 and T040. **US4** extends T046 (same method) → after US3. **US5** needs
  only Phase 2 (JWT) but its IT uses a registered user → after US1.
- Story order: US1 → US2 → US3 → US4; US5 can run after US1 in parallel with US2–US4 (different files except
  `SecurityConfig`, touched by T039 and T056: do those in sequence).
- Polish after all stories; T059 can start as soon as T020 exists.

```
Setup ─▶ Foundational ─▶ US1 ─┬─▶ US2 ─▶ US3 ─▶ US4 ─┐
                              └─▶ US5 ───────────────┴─▶ Polish
```

## Parallel examples

- **Phase 2**: T007, T008, T009, T010 (after T006); T011, T012, T013, T014 (shared, independent; T012 and T013 both touch `GlobalExceptionHandler`, so commit them one after the other); T017, T018, T019, T020, T021.
- **US1 tests**: T022, T023, T024, T025 together; then T026 ∥ T027.
- **US3 tests**: T041 (backend) ∥ T042, T043, T044, T045 (frontend).
- **US5**: T053 ∥ T054 ∥ T055.

## Implementation strategy

1. **MVP = Phases 1–5** (US1–US3, all P1): an account can be created, used, kept across reloads and closed.
   Stop and validate with quickstart.md before going on.
2. US4 (theft detection) and US5 (viewer for 002–005) next; US5 unblocks the Phase 3 lanes in docs/orca-lanes.md,
   so it can be pulled forward right after US1 if those lanes are waiting.
3. Polish last; T058 (XI.5) is a Definition-of-Done item, not optional.
