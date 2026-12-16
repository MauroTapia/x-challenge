# Implementation Plan: Profile and user search

**Branch**: `002-profile-search` | **Date**: 2026-12-16 | **Spec**: [spec.md](./spec.md)

## Summary

Four operations of the `users` module, already in the contract: `GET /users/me`, `PATCH /users/me`,
`GET /users/{username}` and `GET /users?q=`. The profile is one SQL query with correlated counts over `follows` and
`tweets` (read only); the search is an `ILIKE` with keyset pagination. Both live in one `JdbcClient` class in
`users/infrastructure`. Editing is one `UPDATE`. One migration adds the index for the search order.

## Technical Context

**Language/Version**: Java 21

**Primary Dependencies**: Spring Boot 3.5 (Web, Validation, Data JPA, JDBC), Flyway; nothing new

**Storage**: PostgreSQL 16; tables `users` (owner), `follows` and `tweets` (read only)

**Testing**: JUnit 5, AssertJ, Mockito; MockMvc + Testcontainers + contract validator

**Target Platform**: Linux server (Docker Compose)

**Project Type**: web service (backend only in this feature)

**Performance Goals**: a profile in 1 query; a search page in 1 query (SC-004)

**Constraints**: no contract change, no `SecurityConfig` change, no frontend

**Scale/Scope**: 4 operations, 1 migration, about 8 new production classes

## Constitution Check

*Checked before research and again after design: pass, no violations.*

| Rule | How this plan meets it |
|---|---|
| I Contract-first | The contract already covers the 4 operations; every IT calls `contract.matches()` or `responseMatches()` |
| II Tests | One test per scenario (table in tasks.md), seen red first |
| III Modules | Only `users/**`; foreign tables read with `SELECT` in `users/infrastructure` (`TableOwnershipTest`); controllers return DTOs |
| IV Security | `SecurityConfig` already protects `/users/me` and opens the other two. The edited id comes from the token; no 403 is reachable (D10). Authorization and migration listed in review-notes.md |
| V Errors | Typed exceptions and bean validation, through `GlobalExceptionHandler`; no new handler |
| VI Pagination | `Cursor`, `CursorPage`, `PageLimit` of `shared`; index on `(created_at DESC, id DESC)`; test with inserts between pages |
| VII Social writes | Not applicable |
| VIII Flyway | One new file, timestamp version, not in the future |
| IX Simplicity | Counts by query; no cache, no full-text search |
| X Design | Two services with one dependency or two; `@Transactional` only there; DTOs are records; no clock needed |
| XI Logging | Nothing new is logged; a test checks `X-Request-Id` |
| XII REST | 200 for `GET` and `PATCH`; idempotency tested by calling twice; `Location` of register now resolves |
| XIII Retries | None |
| XIV Format | Spotless in `verify` |

## Project Structure

### Documentation (this feature)

```text
specs/002-profile-search/
├── spec.md  plan.md  research.md  data-model.md  quickstart.md  tasks.md
├── decisions.md          # D1–D13
├── review-notes.md       # what the engineer reviews line by line
├── contracts/http-api.md
└── checklists/requirements.md
```

### Source Code (repository root)

```text
backend/src/main/java/com/xchallenge/
├── users/
│   ├── api/
│   │   ├── UserController.java          # the 4 operations
│   │   ├── UpdateProfileRequest.java    # trims, validates
│   │   ├── UserProfileResponse.java     # contract UserProfile
│   │   └── UserSummaryResponse.java     # contract UserSummary
│   ├── application/
│   │   ├── UserProfileService.java      # own, public, update
│   │   └── UserSearchService.java       # search page
│   ├── domain/UserProfile.java          # read model: user + counts + followedByMe
│   └── infrastructure/
│       ├── UserQueries.java             # JdbcClient: profile and search SELECTs
│       └── UserRepository.java          # + updateProfile
└── shared/pagination/CursorCodec.java   # fix: out-of-range date → 400 (own commit)
backend/src/main/resources/db/migration/V2026_12_16_0845__users_created_at_index.sql
backend/src/test/java/com/xchallenge/users/
├── UsersIntegrationTest.java            # base of the ITs: users, follows, tweets and bearers
├── UserProfileIT.java  OwnProfileIT.java  UserSearchIT.java
├── api/UpdateProfileRequestTest.java
└── application/UserProfileServiceTest.java
```

**Structure Decision**: the existing module layout. `UserProfile` sits in `domain` so that `infrastructure` can build it
and `application` return it without a cycle between them.

## Complexity Tracking

No violations.
