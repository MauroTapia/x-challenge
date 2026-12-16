# Implementation Plan: Home timeline and demo seed

**Branch**: `005-timeline-seed` | **Date**: 2026-12-16 | **Spec**: [spec.md](./spec.md) |
**Decisions**: [decisions.md](./decisions.md)

## Summary

`GET /api/v1/timeline` as the contract already defines it: one keyset SQL query (fan-out on read) in
`timeline/infrastructure` over `tweets`, `follows`, `users` and `likes`, reusing `Viewer`, `PageLimit`, `CursorCodec`
and `CursorPage` from `shared`. The seed is an idempotent SQL script with a shell wrapper, outside the application.
Technical choices: [research.md](./research.md).

## Technical Context

**Language/Version**: Java 21; SQL and Bash for the seed

**Primary Dependencies**: Spring Boot 3.5 (Web, `JdbcClient`); nothing new

**Storage**: PostgreSQL 16, existing schema; no migration ([data-model.md](./data-model.md))

**Testing**: JUnit 5, AssertJ, Mockito, MockMvc + Testcontainers + contract validator

**Target Platform**: Linux container; the seed command runs on macOS/Linux with Docker Compose

**Project Type**: web application, backend only in this feature

**Performance Goals**: one query per page, whatever the page size (no N+1); author index used, no `OFFSET`

**Constraints**: no class of `tweets` or `social`; `TableOwnershipTest` and `ArchitectureTest` untouched

**Scale/Scope**: challenge MVP; 1 endpoint, 1 script, 12 demo users

## Constitution Check

*GATE: checked before Phase 0 and again after Phase 1 design. Result: PASS, no violations.*

| Rule | How the plan complies |
|---|---|
| I Contract-first | `getTimeline` is already in the contract and does not change; every IT goes through the validator |
| II Tests ship | Every acceptance scenario has a test, seen red first; coverage ≥ 85 % |
| III Modules | `api → application → domain ← infrastructure`; other modules' tables only read with `SELECT`. The seed is not a module and adds no Java (D1) |
| IV Security | `/timeline` stays out of the public allowlist; the reader comes from `Viewer` only (D7). The demo password is public by design (D3) |
| V Errors | `BadRequestException` / `UnauthorizedException` from `shared.error` |
| VI Pagination | Keyset `(created_at, id)`; test with ties and with inserts between pages |
| VII Idempotent social | N/A (reads) |
| VIII Flyway | No migration. The seed is data, not schema, so it does not go through Flyway |
| IX YAGNI | No cache, no stored timeline, no replies logic |
| X Design | Thin controller, `@Transactional(readOnly = true)` in the service, records, SQL only in `infrastructure` |
| XI Logging | Nothing new to log |
| XII REST | 200 with a page; `GET` called twice gives the same result |
| XIII Retry | None in the backend. The wait in `seed.sh` is a startup wait of a CLI, outside the request path |
| XIV Formatting | Spotless |

**Lane check** (docs/orca-lanes.md): `timeline/**` and the seed are this lane's. Outside it, in separate commits or
named in the summary: `shared/pagination/CursorCodec` (D5), `auth/OptionalAuthIT` (it expected a 404 because the
timeline did not exist yet), README (Seed section) and `AI_WORKFLOW.md`.

## Project Structure

### Documentation (this feature)

```text
specs/005-timeline-seed/
├── spec.md · decisions.md · plan.md · research.md · data-model.md · quickstart.md · tasks.md
├── contracts/seed-command.md
├── checklists/requirements.md
└── review-notes.md      # what the engineer has to look at
```

### Source Code (repository root)

```text
backend/src/main/java/com/xchallenge/timeline/
├── api/TimelineController.java, TimelineTweetResponse.java
├── application/TimelineService.java
├── domain/TimelineTweet.java
└── infrastructure/TimelineRepository.java
backend/src/main/java/com/xchallenge/shared/pagination/CursorCodec.java   # D5
backend/src/test/java/com/xchallenge/timeline/
├── TimelineIT.java, TimelinePaginationIT.java, TimelineFixture.java
├── application/TimelineServiceTest.java
└── SeedIT.java
scripts/seed.sh, scripts/seed.sql
README.md                                                                 # Seed section
```

**Structure Decision**: existing modular monolith; the seed lives in a root `scripts/` directory because it targets the
compose stack, not the backend.

## Complexity Tracking

No violations.
