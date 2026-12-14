# x-challenge Constitution — Golden Rules

Twitter clone MVP for The Flock "AI Verified" challenge. Spring Boot 3 (Java 21) + PostgreSQL 16 + React (Vite, TS).
Source RFC: "RFC — Twitter clone (The Flock AI Verified)". Rubric: Functionality 25 · Testing 25 · Code quality 20 · Process 15 · Docs 10 · Bonus 5.

These rules are **non-negotiable**. `/speckit-plan` must run the *Constitution Check* against them, and
`/speckit-analyze` must flag any violation. Where a rule is enforced by a tool, the tool is named.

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

### V. One error format
- All errors are RFC 7807 Problem Details (`application/problem+json`) produced by the single
  `GlobalExceptionHandler`. Validation errors add an `errors` array of `{field, message}`.
- Status codes: 400 validation, 401 unauthenticated, 403 not owner, 404 missing, 409 conflict (duplicate username/email).
- Never leak stack traces, SQL or internal ids of other users' secrets.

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
- Counters are computed with queries in the MVP. No Redis, no Kafka, no microservices.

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
- [ ] `./mvnw verify` green (coverage ≥ 85 %, ArchUnit green) and `npm test` green
- [ ] Works end to end in the UI, mobile breakpoint included
- [ ] Runbook still works from a clean clone
- [ ] `AI_WORKFLOW.md` entry added

## Governance
This constitution supersedes any other practice or agent suggestion. An agent that cannot satisfy a rule stops and
asks; it does not work around it. Amendments are made by the engineer only, in their own commit
(`docs(constitution): …`), bumping the version.

**Version**: 1.0.0 | **Ratified**: 2026-12-14 | **Last Amended**: 2026-12-14
