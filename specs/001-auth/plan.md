# Implementation Plan: Authentication and minimal User

**Branch**: `001-auth` (implementation worktree; plan written on `docs/001-auth-spec`) | **Date**: 2026-12-14 |
**Spec**: [spec.md](./spec.md) | **Decisions**: [decisions.md](./decisions.md)

## Summary

Email/password registration and sign-in, a 15-minute HS256 access token and a 7-day sliding refresh token in an
`HttpOnly` cookie, rotated on every use with family-wide revocation on reuse, and logout by cookie. A minimal
`User` in `users` reached by `auth` only through `users/application`. A JWT filter classifies every request as
anonymous / user / rejected and exposes a `Viewer` in `shared/web` so 002–005 can compute
`followedByMe`/`likedByMe` without Spring Security. On the client, one serialized refresh (cross-tab lock),
replay-once on 401, start-up refresh, cross-tab logout and `X-Request-Id` on every request. Covers constitution
XI.5 and XIII.4. Technical choices: [research.md](./research.md) (R1–R13).

## Technical Context

**Language/Version**: Java 21 (backend), TypeScript 5.9 (frontend)

**Primary Dependencies**: Spring Boot 3 (Web, Security, Data JPA, Validation), jjwt 0.12.6, Flyway; React 19,
TanStack Query 5, openapi-fetch 0.17, React Router 7

**Storage**: PostgreSQL 16 — existing `users`, `refresh_tokens` + one new migration ([data-model.md](./data-model.md))

**Testing**: JUnit 5, AssertJ, Mockito, MockMvc + Testcontainers + contract validator, ArchUnit, OutputCapture;
Vitest + Testing Library + MSW

**Target Platform**: Linux container (backend), evergreen browsers incl. Safari (frontend)

**Project Type**: web application (Spring Boot modular monolith + React SPA)

**Performance Goals**: auth endpoints dominated by BCrypt (cost 10, ~100 ms); no other target for the MVP

**Constraints**: no secrets in logs even at DEBUG; refresh at most once per credential under concurrency; works
from `cp .env.example .env && docker compose up`

**Scale/Scope**: challenge MVP; 4 endpoints, 2 entities, 1 migration, client session layer

## Constitution Check

*GATE: checked before Phase 0 and again after Phase 1 design. Result: PASS, no violations.*

| Rule | How the plan complies |
|---|---|
| I Contract-first | Two `feat(api)` commits land before any code ([contracts/openapi-changes.md](./contracts/openapi-changes.md)); every IT goes through the validator; `gen:api` regenerated |
| II Tests ship | Every acceptance scenario → a test (see quickstart list); red first; coverage ≥ 85 % |
| III Modules | `User`/`UserRepository` in `users`; `auth` uses `users/application/UserAccountService` returning records (R1); entities never leave through controllers |
| IV Security | BCrypt; refresh random + SHA-256 + rotated + revocable; 15-min JWT; secrets via env; password/token code, authorization and the migration reviewed line by line |
| V Errors | Only typed exceptions: new `UnauthorizedException` (401 for login/refresh, V.3) and `ConflictException` with `errors` (small commits in shared); filter 401s via `ProblemSecurityHandlers` with `requestId` |
| VI Pagination | N/A (no list endpoint) |
| VII Idempotent social | N/A; logout idempotent per XII.5 |
| VIII Flyway | New file `V2026_12_15_1000__refresh_token_family.sql`; initial migration untouched |
| IX YAGNI | No email verification, reset, rate limit, absolute session cap, token purge (documented risks) |
| X.1 Dependency direction | Spring Data repos in `infrastructure` used by `application`; JWT/crypto adapters in `auth/infrastructure` |
| X.2 ≤ 5 deps | `AuthService` (UserAccountService, PasswordEncoder, RefreshTokenService, JwtService, Clock) = 5; split if it grows |
| X.3 Thin controllers / tx | `@Transactional` only in `application`, `readOnly = true` on queries (`findCredentialsByEmail`); controller throws `UnauthorizedException` after the tx commits (R5) |
| X.4 Clock | `Clock` bean in `shared/config`; JWT, refresh expiry and `createdAt` use it |
| X.5 Records | `RegisterRequest`, `LoginRequest`, `AuthResponse` are records |
| X.7 Front data access | Everything lives in `src/api` and `src/auth`; ESLint rule unchanged |
| XI.1–XI.2 Request id | Already in place; CORS now allows/exposes `X-Request-Id` (R7) |
| XI.5 No secrets | `AuthLoggingIT` at DEBUG over the four endpoints (R11) |
| XI.6 Levels | INFO business events, WARN reuse only (Q21) |
| XI.7 Client request id | `authMiddleware` sets `X-Request-Id` (Q20); `formatApiError` puts the `requestId` in user-facing messages; both tested |
| XII REST | register 201 + `Location`; logout 204 empty body, called twice; login/refresh/register marked non-idempotent |
| XIII.1/XIII.4 Retry | auth calls never auto-retried; single shared refresh, replay once (R12) |
| XIV Formatting | Spotless + Prettier unchanged; no mixed `style:` commits |

**Lane check** (docs/orca-lanes.md): all files are in lane `001-auth` except four shared touches, each a small
separate commit named in the PR: `shared/error/UnauthorizedException` + its `GlobalExceptionHandler` branch,
`shared/error/ConflictException` + `GlobalExceptionHandler` (field errors), `shared/web/Viewer`,
`shared/config/ClockConfig`. Plus the contract commits.

## Project Structure

### Documentation (this feature)

```text
specs/001-auth/
├── decisions.md         # grill Q1–Q23
├── spec.md
├── plan.md              # this file
├── research.md          # R1–R13
├── data-model.md
├── quickstart.md
├── contracts/openapi-changes.md
├── checklists/requirements.md
└── tasks.md             # /speckit-tasks (not created here)
```

### Source Code (repository root)

```text
contracts/openapi.yaml                       # commits A and B
.env.example                                 # long dev-only JWT_SECRET, COOKIE_SECURE
backend/src/main/resources/
├── application.yml                          # app.jwt.* → app.auth.* (+ cookie-secure)
└── db/migration/V2026_12_15_1000__refresh_token_family.sql
backend/src/main/java/com/xchallenge/
├── shared/
│   ├── config/ClockConfig.java              # Clock bean (X.4)
│   ├── error/ConflictException.java         # + List<FieldError>
│   ├── error/UnauthorizedException.java     # 401 for login/refresh (V.3)
│   ├── error/GlobalExceptionHandler.java    # errors on 409; 401 branch
│   └── web/Viewer.java
├── users/
│   ├── domain/User.java
│   ├── infrastructure/UserRepository.java
│   └── application/{UserAccountService, UserAccount, UserCredentials}.java
└── auth/
    ├── api/{AuthController, RegisterRequest, LoginRequest, AuthResponse, MaxUtf8Bytes(+Validator), RefreshCookies}.java
    ├── application/{AuthService, RefreshTokenService, RefreshTokenGenerator, RotationResult, AuthProperties}.java
    ├── domain/{RefreshToken, RevokedReason}.java
    └── infrastructure/
        ├── RefreshTokenRepository.java
        └── security/{SecurityConfig*, ProblemSecurityHandlers, JwtService, JwtAuthenticationFilter,
                      UserPrincipal, ViewerArgumentResolver, AuthWebConfig}.java
backend/src/test/java/com/xchallenge/
├── architecture/ArchitectureTest.java       # + no Spring Security outside auth
├── auth/…  {AuthRegisterIT, AuthLoginIT, AuthRefreshIT, AuthLogoutIT, OptionalAuthIT, AuthLoggingIT,
│            JwtServiceTest, RefreshTokenServiceTest, MaxUtf8BytesValidatorTest, AuthPropertiesTest}
└── users/application/UserAccountServiceTest.java
frontend/src/
├── api/client.ts                            # middleware: request id, bearer, 401 → refresh + replay
├── api/formatApiError.ts                    # user-facing message incl. requestId (XI.7, FR-024)
├── api/session/{withAuthLock, refreshCoordinator, logout, broadcast, safeNext}.ts (+ tests)
├── auth/{AuthProvider, useAuth}.tsx, ProtectedRoute.tsx (loader)
├── App.tsx, main.tsx                        # wire AuthProvider (replaces isAuthenticated prop)
└── test/handlers.ts                         # /auth/* handlers with rotation state
```

**Structure Decision**: existing web-application monorepo (`backend/` modular monolith, `frontend/` SPA). No new
modules; `auth` and `users` packages get their `api/application/domain/infrastructure` layers.

## Delivery order (for /speckit-tasks)

1. Already on `main` with the specs: contract A (Q2, Q3, Q19, Q22) and `UnauthorizedException`. In the worktree:
   contract B (descriptions, cookie attributes).
2. Migration + entities + `ClockConfig` (data model reviewed line by line).
3. Shared touches: `ConflictException` field errors; `Viewer`.
4. US1 register → US2 login/logout → US3/US4 refresh & reuse → US5 JWT filter + `Viewer` resolver + ArchUnit rule.
5. `AuthLoggingIT` (XI.5).
6. Frontend: `formatApiError` → `safeNext` → coordinator + two-tab test → middleware (request id, single refresh, replay) →
   `AuthProvider`/`ProtectedRoute` → broadcast logout (listener unit-tested, SC-008).
7. `.env.example`, README (secret generation, `COOKIE_SECURE`, known risks), `AI_WORKFLOW.md` entry.

## Complexity Tracking

No constitution violations to justify.

Flagged for the engineer's review (technical consequences, not new product decisions):
- The JWT filter ignores `Authorization` on `/api/v1/auth/**` (R6), and the client does not send it there.
- `getTweet` was missing from the public allowlist in `SecurityConfig`; this lane adds it (R7).
- `AuthService` sits at the 5-dependency limit (X.2).
