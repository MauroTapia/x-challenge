<!--
Sync Impact Report (1.2.0)
- Version change: 1.1.0 → 1.2.0 (MINOR: principle III gains an exception, nothing removed)
- Modified principle: III. Modular monolith by feature → a module may read another module's tables with SQL from its
  own `infrastructure`; only the owner of a table writes it. Enforced by TableOwnershipTest
- Reason: profile counters, `likeCount`, `likedByMe` and `followedByMe` cross modules; going through `application` would
  create cycles (users ↔ social) or N+1 queries. It was a decision pending validation in docs/orca-lanes.md
- Templates: not modified (read the constitution at runtime)

Previous report (1.1.0)
- Version change: 1.0.0 → 1.1.0 (MINOR: new principles and materially expanded guidance, nothing removed)
- Modified principles:
  - V. One error format → V. Errors: one format, one place (exception hierarchy, logging per status class,
    requestId in Problem, no ResponseStatusException)
  - IX. Simplicity (YAGNI): bonus scope from enunciado section 6 made explicit
    (Docker kept working, reply threads, optional SSE; images, notifications and retweets excluded)
- Added principles: X. Design (SOLID applied) · XI. Logging and correlation id · XII. REST semantics ·
  XIII. Retry policy · XIV. Formatting (Spotless)
- Added: enforcement tags legend; Definition of Done items for formatting, request id and REST semantics
- Removed sections: none
- Header: names the enunciado ("Technical Challenge — Twitter Clone", sections 4 required, 6 bonus)
- Engineer's revision before commit: X.1 first proposed repository ports in `domain` implemented by Spring
  Data in `infrastructure`; replaced by Spring Data repositories in `infrastructure` used directly by
  `application`, as ArchitectureTest requires (see AI_WORKFLOW.md)
- Templates: not modified (read the constitution at runtime)
- Deferred TODOs (rules whose enforcement does not exist yet; each lands in its own commit):
  - TODO(ARCHUNIT): rules V.2, X.1–X.5 and XIII.6 are not yet in ArchitectureTest
  - TODO(SPOTLESS): spotless-maven-plugin (palantir-java-format) bound to verify; one `style:` commit
  - TODO(PRETTIER): Prettier + `format:check` script + CI step in the frontend job
  - TODO(ESLINT): no-restricted-imports rule for openapi-fetch outside src/api (X.7)
  - TODO(REQUEST_ID): RequestIdFilter + log pattern in shared; X-Request-Id middleware in the frontend client
  - TODO(RETRY): shouldRetry predicate in the frontend; main.tsx currently retries every query once, 4xx included
  - TODO(CONTRACT): proposed separately (Location on 201s, GET /tweets/{id}, X-Request-Id, Problem.requestId).
    Problem.requestId stays optional until RequestIdFilter lands, so every commit keeps building
Remove this comment before committing.
-->
# x-challenge Constitution — Golden Rules

Twitter clone MVP for The Flock "AI Verified" challenge. Spring Boot 3 (Java 21) + PostgreSQL 16 + React (Vite, TS).
Enunciado: "Technical Challenge — Twitter Clone" (section 4 = required features, section 6 = bonus).
Source RFC: "RFC — Twitter clone (The Flock AI Verified)". Rubric: Functionality 25 · Testing 25 · Code quality 20 · Process 15 · Docs 10 · Bonus 5.

These rules are **non-negotiable**. `/speckit-plan` must run the *Constitution Check* against them, and
`/speckit-analyze` must flag any violation. Where a rule is enforced by a tool, the tool is named.

Every rule from principle V onward ends with how it is checked:
**[ArchUnit]** `ArchitectureTest` · **[test]** a unit or integration test · **[CI]** a build or lint step
that fails the pipeline · **[review]** the engineer's line-by-line review of the diff.
A rule nobody can check is not a rule: propose its check or drop it.

## Core Principles

### I. Contract-first (NON-NEGOTIABLE)
- `contracts/openapi.yaml` is the single source of truth for the HTTP API. A change to an endpoint starts by
  editing the contract, in its own commit, before any code.
- Backend integration tests validate **every** request/response against the contract
  (`ContractValidation` in `IntegrationTest`). A response that drifts from the contract fails the build.
- Frontend API types are **generated** from the contract (`npm run gen:api`) and never hand-written.
- Base path `/api/v1`, JSON, camelCase fields, ISO-8601 UTC timestamps, UUID ids.

### II. Tests ship with the feature (NON-NEGOTIABLE)
- Every acceptance criterion in a spec maps to at least one test, named after the behaviour
  (`should_return_403_when_deleting_someone_elses_tweet`).
- Red → green: a new test must be seen failing before the implementation makes it pass.
- Backend line coverage ≥ 85 % (JaCoCo `check` fails the build below that). The enunciado minimum is 80 %.
- Pyramid:
  | Level | Scope | Tools |
  |---|---|---|
  | Unit | domain rules, validators, cursor codec, services with fakes; no Spring context | JUnit 5, AssertJ, Mockito |
  | Integration | each endpoint: happy path + 400/401/403/404/409 as applicable | `@SpringBootTest`, MockMvc, Testcontainers PostgreSQL, OpenAPI validator |
  | Frontend | login, create tweet, follow (required) + components with logic | Vitest, Testing Library, MSW |
  | E2E | full auth flow: register → login → protected route → logout | Playwright |
- No `@Disabled`, `.skip` or `.only` on `main`. No mocking of the class under test. No sleeping in tests.

### III. Modular monolith by feature (enforced by ArchUnit)
- Packages under `com.xchallenge`: `auth`, `users`, `tweets`, `social`, `timeline`, `shared`.
- Inside a module: `api` (controllers + DTOs) → `application` (services) → `domain` (entities, rules) ←
  `infrastructure` (repositories, adapters).
- Controllers never touch repositories. Entities never leave the module through an API: controllers return DTOs.
- A module may call another module **only** through that module's `application` package. Never import another
  module's `domain` or `infrastructure`.
- **Exception, reads only:** a module may read another module's tables with SQL, from its own `infrastructure`. Each
  table is written only by the module that owns it; no other module maps it to an entity. The owners are listed in
  `docs/orca-lanes.md`. **[test]** `TableOwnershipTest`.
- `shared` holds cross-cutting code only (errors, pagination, security plumbing). It depends on no feature module.
- Constructor injection only; no field `@Autowired`. No Lombok on JPA entities.

### IV. Security by default
- Every endpoint requires authentication unless it is in the public allowlist in `SecurityConfig`
  (owned by the `auth` lane; other lanes request changes).
- Authorization over a resource (delete tweet, edit profile) is checked in the service and covered by a 403 test.
- Passwords: BCrypt. Refresh tokens: random, stored **hashed**, rotated on every use, revocable. Access JWT: 15 min.
- No secrets in the repo: all config via env vars listed in `.env.example`.
- Human review line by line (never delegated blindly to AI): password/token handling, per-resource authorization,
  data model and migrations.

### V. Errors: one format, one place
1. All errors are RFC 7807 Problem Details (`application/problem+json`) produced by the single
   `GlobalExceptionHandler`. Validation errors add an `errors` array of `{field, message}`. **[test]**
2. Only `com.xchallenge.shared.error` declares `@RestControllerAdvice` or `@ExceptionHandler`, and nothing
   outside it uses `ResponseStatusException`. **[ArchUnit]**
3. Domain and application code signal failures with typed exceptions from `shared.error`
   (`NotFoundException`, `ForbiddenException`, `ConflictException`, `ValidationException`). Each type maps to
   exactly one status in the handler. **[test]** one handler test per type.
4. Status codes: 400 validation, 401 unauthenticated, 403 not owner, 404 missing, 409 conflict
   (duplicate username/email). Spring's own 405/406/415 also come out as Problem Details. **[test]**
5. Every Problem carries `requestId` (see XI). **[test]**
6. A 5xx returns a generic `detail` and is logged once at ERROR with the stack trace. A 4xx is logged at
   INFO or below, without a stack trace. **[test]** with `OutputCaptureExtension`.
7. Never leak stack traces, SQL, class names or another user's data in a response. **[test]** for 500 +
   `server.error.include-*: never`.
8. No empty `catch`, no catch-and-ignore. Code that catches either rethrows with the cause or handles the
   error fully. No `try/catch` in controllers. **[review]**

### VI. Cursor pagination, never OFFSET
- Every list endpoint takes `?cursor=<opaque>&limit=<1..50, default 20>` and returns `{ items, nextCursor }`.
- The cursor encodes `(created_at, id)` of the last item; queries use keyset `WHERE (created_at, id) < (:ts, :id)`
  over an index. A test proves no duplicates/gaps when new rows arrive between pages.

### VII. Idempotent social writes
- `POST` follow/like twice = one row (composite PK + `ON CONFLICT DO NOTHING`), responds 204.
- `DELETE` of something that does not exist = 204. Following yourself = 400.

### VIII. Schema only through Flyway
- `spring.jpa.hibernate.ddl-auto=validate`. Migrations are immutable once merged to `main`.
- Version with a timestamp so parallel worktrees never collide: `V2026_12_14_1700__add_x.sql`.
- Soft delete for tweets (`deleted_at`); queries exclude deleted rows.

### IX. Simplicity (YAGNI)
- Scope is exactly section 4 of the enunciado (see RFC "Alcance del MVP"). Bonus features only after every
  required feature is done, tested and merged.
- Bonus scope (enunciado section 6, decided in the RFC), in this order:
  1. Docker: `docker compose up -d --build` brings up the whole stack. Already delivered; it MUST keep working.
  2. Reply threads: tweets with `parent_id` plus thread view.
  3. Real-time timeline over SSE, only if time remains after 2.
  Image uploads, notifications and retweets are out of scope. Adding one requires amending this principle.
- Counters are computed with queries in the MVP. No Redis, no Kafka, no microservices.

### X. Design (SOLID applied)
SOLID is applied through these concrete rules, not cited in the abstract.
1. **Dependency direction.** Repositories are Spring Data interfaces in `infrastructure`, as
   `ArchitectureTest` already requires, and `application` services use them directly: the Spring Data
   interface is the abstraction, so there is no extra port or adapter layer. `domain` never depends on
   `infrastructure`, `application` or `api`. Raw data access (`EntityManager`, `JdbcTemplate`) lives only in
   `infrastructure`. **[ArchUnit]**
2. **Single responsibility.** A `@Service` constructor takes at most 5 dependencies. **[ArchUnit]**
   One application service per use-case group (`TweetCommandService`, `TweetQueryService`). A class over
   250 lines needs a reason in the PR. **[review]**
3. **Thin controllers.** Controllers map HTTP to a service call and back: no business rules, no
   `@Transactional`. Transactions start only in `application`; query methods are `readOnly = true`.
   **[ArchUnit]** for the annotation placement, **[review]** for the rest.
4. **Testable time and ids.** No `Instant.now()`, `LocalDateTime.now()`, `OffsetDateTime.now()` or
   `System.currentTimeMillis()` outside the `Clock` configuration: inject `java.time.Clock`. **[ArchUnit]**
5. **Immutable DTOs.** Classes in `..api..` whose names end in `Request` or `Response` are Java records.
   **[ArchUnit]**
6. **Open/closed, Liskov, interface segregation.** Ports are small and owned by the module that uses them.
   No `instanceof` chains dispatching over domain types. No override that throws
   `UnsupportedOperationException`. **[review]**
7. **Frontend.** Components never call `fetch` or `openapi-fetch` directly. Data access lives in `src/api`
   hooks built on TanStack Query. **[CI]** ESLint `no-restricted-imports`.

### XI. Logging and correlation id
1. A `RequestIdFilter` in `shared` runs before Spring Security. It takes `X-Request-Id` from the request if it
   matches `^[A-Za-z0-9-]{8,64}$`, and generates a UUID otherwise. It puts the value in the MDC as `requestId`,
   echoes it in the `X-Request-Id` response header of **every** response (401, 403 and 500 included), and
   clears the MDC in `finally`. **[test]** integration tests for: echoed, generated, invalid replaced, 401
   carries it.
2. Every log line includes the request id (`logging.pattern.level` with `%X{requestId:-}`). **[test]**
   `OutputCaptureExtension`.
3. One INFO access-log line per request: method, route template, status, duration in ms. **[test]**
4. SLF4J only. No `System.out`, no `printStackTrace`, no `java.util.logging`. **[ArchUnit]** (already in place)
5. Never log passwords, access or refresh tokens, `Authorization` or `Cookie` headers, or `/auth/**` request
   bodies. **[test]** a login test asserts the captured output contains neither the password nor the
   tokens. **[review]**
6. Levels: ERROR = a 5xx or a bug someone must act on. WARN = suspicious but handled (refresh-token reuse,
   rejected request id). INFO = access log and business events (user registered, tweet deleted).
   DEBUG is off by default. **[review]**
7. The frontend client sets `X-Request-Id: crypto.randomUUID()` on every request. Error messages shown to the
   user include the `requestId` from the Problem. **[test]** Vitest + MSW.

### XII. REST semantics
1. A create returns **201** with a `Location` header (path under `/api/v1`) and the new representation in the
   body: `POST /auth/register` → `/api/v1/users/{username}`, `POST /tweets` → `/api/v1/tweets/{id}`.
   **[test]**
2. Every `Location` target is a `GET` operation in the contract. **[review]** of the contract diff.
3. **204** with an empty body for `DELETE`, follow/unfollow, like/unlike and logout. **[test]** asserts
   status and empty body.
4. **200** with the representation for `GET` and `PATCH`.
5. **Idempotency.** `GET`, `DELETE`, `PATCH` and the follow/like `POST`s are idempotent: calling twice leaves
   the same state and returns the same status. **[test]** each one is called twice in its integration test.
   `POST /tweets`, `/auth/register`, `/auth/login` and `/auth/refresh` are not idempotent, and the contract
   says so in their descriptions. No `Idempotency-Key` in the MVP.
6. `GET` never changes state. **[review]**, backed by `readOnly = true` (X.3).
7. Paths are plural lowercase nouns. The only verbs are the toggle sub-resources `/follow` and `/like`.
   **[review]** of the contract diff.
8. A response may only use a status the contract declares for that operation. **[test]** the contract
   validator (I).

### XIII. Retry policy
1. The frontend auto-retries only safe or idempotent calls: `GET` queries, `DELETE`, follow/unfollow,
   like/unlike and logout. `POST /tweets`, register, login, refresh and `PATCH /users/me` are never retried
   automatically. **[test]** unit test of the `shouldRetry` predicate.
2. A retry happens only on a network error, 408, 502, 503 or 504. Never on another 4xx or on 500, which is a
   bug that a retry does not fix. **[test]**
3. At most 2 retries, with exponential backoff and jitter (300 ms × 2ⁿ, capped at 2 s). **[test]**
4. On 401 the client refreshes once and replays the original request once. Concurrent 401s share a single
   refresh call. If the refresh fails, the session is cleared and the user goes to `/login`. **[test]** MSW.
   Auth code: **[review]** line by line (IV).
5. Tests run with retries disabled (`retry: false` in the test `QueryClient`). **[review]**
6. The backend has no retry loops in the request path and no `@Retryable`. A failed call returns its error.
   Startup order is handled by the compose healthcheck, not by retries in code. **[ArchUnit]**

### XIV. Formatting (Spotless)
1. Backend: `spotless-maven-plugin` with `palantir-java-format` (4-space indent, as the code already uses),
   `removeUnusedImports`, trailing whitespace trimmed and a final newline. Its `check` goal is bound to
   `verify`, so `./mvnw verify` fails on unformatted code. Fix with `./mvnw spotless:apply`. **[CI]**
2. Frontend: Prettier with `npm run format:check` in the CI frontend job, next to the existing ESLint step.
   **[CI]**
3. A root `.editorconfig` matches both formatters. **[review]**
4. Formatting-only changes go in their own `style:` commit, never mixed with behaviour. Adopting a formatter
   reformats the codebase in a single `style:` commit. **[review]** of the history.

## Development Workflow

1. **Grill** (`/grill-me`) the feature idea until the design tree is empty.
2. **Specify** (`/speckit-specify`) → **Clarify** (`/speckit-clarify`) → **Plan** (`/speckit-plan`, includes the
   contract diff and the Constitution Check) → **Tasks** (`/speckit-tasks`) → **Analyze** (`/speckit-analyze`).
3. **Implement** (`/speckit-implement`) in small increments: contract → failing tests → code → green → refactor.
4. One spec-kit feature = one git branch/worktree (`NNN-feature-name`). Parallel lanes run in Orca, one agent per worktree.
5. Merge to `main` with `git merge --no-ff` after CI is green. **Never squash, never force-push `main`.**
6. Conventional Commits (`feat(tweets): …`, `test(auth): …`), small, each one builds.
7. Update `AI_WORKFLOW.md` per feature: what was delegated, what was changed and why ("la IA propuso X, lo cambié por Y porque…").

## Definition of Done (per feature)
- [ ] Contract updated and validated by integration tests
- [ ] Every acceptance criterion has a test; tests seen red then green
- [ ] `./mvnw verify` green (coverage ≥ 85 %, ArchUnit green, Spotless clean) and `npm test`, `npm run lint`,
      `npm run format:check` green
- [ ] New endpoints: status codes per XII (201 + `Location`, 204 empty body) and `X-Request-Id` covered by tests
- [ ] Works end to end in the UI, mobile breakpoint included
- [ ] Runbook still works from a clean clone
- [ ] `AI_WORKFLOW.md` entry added

## Governance
This constitution supersedes any other practice or agent suggestion. An agent that cannot satisfy a rule stops and
asks; it does not work around it. Amendments are made by the engineer only, in their own commit
(`docs(constitution): …`), bumping the version.

**Version**: 1.2.0 | **Ratified**: 2026-12-14 | **Last Amended**: 2026-12-16
