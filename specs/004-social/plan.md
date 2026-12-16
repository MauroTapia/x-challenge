# Implementation Plan: Social — follows and likes

**Branch**: `004-social` | **Date**: 2026-12-16 | **Spec**: [spec.md](./spec.md) | **Decisions**: [decisions.md](./decisions.md)

## Summary

Six operations of the contract: follow/unfollow, like/unlike, and the followers/following lists. Writes are single
idempotent SQL statements on `follows` and `likes`; lists use keyset pagination joined with `users`. Backend only.

## Technical Context

**Language/Version**: Java 21

**Primary Dependencies**: Spring Boot 3 (Web, Data JPA), Flyway

**Storage**: PostgreSQL 16; existing `follows` and `likes`, plus one index migration ([data-model.md](./data-model.md))

**Testing**: JUnit 5, AssertJ, Mockito, MockMvc + Testcontainers + contract validator, ArchUnit

**Target Platform**: Linux container

**Project Type**: web application (modular monolith); only `backend/` changes

**Performance Goals**: every list page is an index range scan; no other target for the MVP

**Constraints**: no change to `users/**`, `tweets/**`, `SecurityConfig` or `frontend/**`

**Scale/Scope**: 6 operations, 2 entities, 1 migration

## Constitution Check

*GATE: checked before Phase 0 and again after Phase 1. Result: PASS, no violations.*

| Rule | How the plan complies |
|---|---|
| I Contract-first | `feat(api)` commit first (D2); every IT goes through the validator |
| II Tests ship | one test per acceptance scenario, red first |
| III Modules | users by `UserAccountService`; `users` and `tweets` read with SELECT from `social/infrastructure` |
| IV Security | `SecurityConfig` untouched; actor only from `Viewer` (R4); authorization and migration listed in review-notes.md |
| V Errors | `NotFoundException`, `BadRequestException`, `UnauthorizedException`; no handler changes |
| VI Pagination | `CursorPage`, `PageLimit`, `CursorCodec`; keyset over the indexes of D7; test with inserts between pages |
| VII Idempotent social | `ON CONFLICT DO NOTHING`; DELETE always 204; self-follow 400 |
| VIII Flyway | one new timestamped file |
| IX YAGNI | no counters, no "who liked" list |
| X Design | Spring Data repositories (D1); `FollowService`, `LikeService`; `@Transactional` in application, `readOnly` on lists; `Clock` injected; record DTO |
| XI Logging | nothing new logged |
| XII REST | 204 empty body, each write called twice; only declared statuses |
| XIII Retry | none in the backend |
| XIV Formatting | Spotless |

**Lane check**: everything in `social/**`, except three small separate commits: the contract (D2),
`shared/pagination/CursorCodec` (D11) and the `AI_WORKFLOW.md` entry.

## Project Structure

### Documentation (this feature)

```text
specs/004-social/
├── spec.md, decisions.md, plan.md, research.md, data-model.md, quickstart.md, tasks.md
├── contracts/openapi-changes.md
├── checklists/requirements.md
└── review-notes.md      # authorization and migration, for the engineer's line-by-line review
```

### Source Code (repository root)

```text
contracts/openapi.yaml
backend/src/main/resources/db/migration/V2026_12_16_0845__follows_keyset_indexes.sql
backend/src/main/java/com/xchallenge/social/
├── api/{FollowController, LikeController, UserSummaryResponse}.java
├── application/{FollowService, LikeService}.java
├── domain/{Follow, FollowId, Like, LikeId}.java
└── infrastructure/{FollowRepository, FollowedUserRow, LikeRepository}.java
backend/src/test/java/com/xchallenge/social/
├── SocialFixtures.java, FollowIT.java, FollowListIT.java, LikeIT.java
├── api/{FollowControllerTest, LikeControllerTest}.java
└── infrastructure/FollowSchemaIT.java
```

**Structure Decision**: the existing `social` package gets its four layers; no new module.

## Complexity Tracking

No constitution violations to justify.
