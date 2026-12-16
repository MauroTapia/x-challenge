# Implementation Plan: Tweets

**Branch**: `003-tweets` | **Date**: 2026-12-16 | **Spec**: [spec.md](./spec.md) | **Decisions**: [decisions.md](./decisions.md)

## Summary

Backend module `tweets`: create, read, soft-delete and list by author, behind the four operations the contract already
defines. Writes go through a JPA entity; reads are one SQL query that joins the author and computes `likeCount` and
`likedByMe`. Keyset pagination on `(created_at, id)` with the shared cursor classes. No migration, no security change.

## Technical Context

**Language/Version**: Java 21

**Primary Dependencies**: Spring Boot 3 (Web, Validation, Data JPA, `JdbcClient`); nothing new

**Storage**: PostgreSQL 16, existing tables `tweets` (owned), `users` and `likes` (read only); no migration (D1)

**Testing**: JUnit 5, AssertJ, Mockito; MockMvc + Testcontainers + contract validator; ArchUnit

**Target Platform**: Linux container

**Project Type**: web application; backend only in this feature

**Performance Goals**: one query per page, whatever its size (SC-005)

**Constraints**: every status declared in the contract (XII.8); no 5xx from malformed input (SC-004)

**Scale/Scope**: 4 operations, 1 entity

## Constitution Check

*GATE: checked before Phase 0 and again after Phase 1 design. Result: PASS, no violations.*

| Rule | How the plan complies |
|---|---|
| I Contract-first | `feat(api)` commit adds the missing 400s before any code ([contracts/openapi-changes.md](./contracts/openapi-changes.md)); every IT goes through the validator |
| II Tests | Every scenario maps to a test in tasks.md, seen red first |
| III Modules | `api → application → domain ← infrastructure`; `users` through `UserAccountService`; `users` and `likes` tables only with `SELECT` in `tweets/infrastructure` |
| IV Security | Author check in `TweetCommandService` + 403 test; `SecurityConfig` untouched; listed in review-notes.md |
| V Errors | `NotFoundException`, `ForbiddenException`, `UnauthorizedException`, Bean Validation; no handler changes |
| VI Pagination | `(created_at, id) < (:ts, :id)` over `tweets_author_created_idx`; test with rows created and deleted between pages |
| VII Social writes | N/A |
| VIII Flyway | No migration; `deleted_at` filter in the one SQL used by every read |
| IX YAGNI | Counters by query; no `parent_id`; no replies |
| X | `TweetCommandService` (3 deps) and `TweetQueryService` (2); `Clock` injected; records; transactions only in `application`, `readOnly` on reads |
| XI | INFO on create and delete, ids only |
| XII | 201 + `Location`; 204 empty, called twice; GET called twice |
| XIII | No retries |
| XIV | Spotless in `verify` |

**DoD items that do not apply**: UI end to end and `npm` checks: no frontend in this feature. Consequence of the contract
commit on the generated `schema.d.ts`: see D7.

**Lane check**: everything is in `tweets/**` except `contracts/openapi.yaml` (D7), `shared/pagination/CursorCodec` (D14),
and `SpringMvcErrorsIT`/`SecurityConfigIT` (D15), each in its own small commit.

## Project Structure

### Documentation (this feature)

```text
specs/003-tweets/
├── spec.md, decisions.md, plan.md, research.md, data-model.md, quickstart.md, tasks.md
├── review-notes.md            # authorization and migrations for the engineer's line-by-line review
├── contracts/openapi-changes.md
└── checklists/requirements.md
```

### Source Code (repository root)

```text
contracts/openapi.yaml
backend/src/main/java/com/xchallenge/
├── shared/pagination/CursorCodec.java          # range check (D14)
└── tweets/
    ├── api/{TweetController, CreateTweetRequest, TweetResponse}.java
    ├── application/{TweetCommandService, TweetQueryService, TweetView}.java
    ├── domain/Tweet.java
    └── infrastructure/{TweetRepository, TweetViewQueries}.java
backend/src/test/java/com/xchallenge/tweets/
├── TweetFixtures.java                          # users, tweets and likes by SQL; bearer tokens
├── {CreateTweetIT, GetTweetIT, DeleteTweetIT, UserTweetsIT}.java
├── api/CreateTweetRequestTest.java
├── application/TweetCommandServiceTest.java
└── domain/TweetTest.java
```

**Structure Decision**: the existing empty `tweets` module gets its four layers. One controller, because the four
operations share the contract tag `tweets`.

## Complexity Tracking

No constitution violations to justify.
