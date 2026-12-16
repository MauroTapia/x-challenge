---
description: "Tasks for 005-timeline-seed"
---

# Tasks: Home timeline and demo seed

**Input**: `specs/005-timeline-seed/` — [plan.md](./plan.md), [spec.md](./spec.md), [decisions.md](./decisions.md),
[research.md](./research.md), [data-model.md](./data-model.md), [contracts/seed-command.md](./contracts/seed-command.md)

**Tests**: REQUIRED (constitution II): written first and seen failing.

**Review**: by request of the engineer the agent does not stop between tasks. Authorization and data written to other
modules' tables are listed in [review-notes.md](./review-notes.md).

**Commits**: small Conventional Commits that build; a task is ticked in the commit that implements it.

Paths: `BE/…` is `backend/src/main/java/com/xchallenge/…`, `BT/…` is `backend/src/test/java/com/xchallenge/…`.

---

## Phase 1: Setup

- [X] T001 Commit the design documents in `specs/005-timeline-seed/`

## Phase 2: Foundational (shared file, own commit)

- [X] T002 Failing cases in `BT/shared/pagination/CursorCodecTest.java`: cursors dated before 1970 or after 9999 → 400; then reject them in `BE/shared/pagination/CursorCodec.java` (D5, R4, spec edge case 1)

---

## Phase 3: User Story 1 - Read my home timeline (P1) 🎯 MVP

**Goal**: first page with own and followed tweets, likes included.

**Independent Test**: follow one user and not another; only the first one's tweets and one's own appear.

- [X] T003 [US1] Test helper `BT/timeline/TimelineFixture.java`: users, tweets with a given time, follows, likes, bearer, and cleanup by email domain
- [X] T004 [US1] Failing `BT/timeline/TimelineIT.java`: US1 scenarios 1–7, a session whose user no longer exists, the same `GET` twice gives the same body (XII.5), every exchange validated against the contract
- [X] T005 [P] [US1] Failing `BT/timeline/application/TimelineServiceTest.java`: an anonymous `Viewer` → `UnauthorizedException` without touching the repository (D7, FR-008)
- [X] T006 [US1] Implement `BE/timeline/domain/TimelineTweet.java` (fields and filters: data-model.md `TimelineTweet.id`, `TimelineTweet.content`, `TimelineTweet.createdAt`, `TimelineTweet.authorId`, `TimelineTweet.authorUsername`, `TimelineTweet.authorDisplayName`, `TimelineTweet.likeCount`, `TimelineTweet.likedByMe`), `BE/timeline/infrastructure/TimelineRepository.java` (R1, R2), `BE/timeline/application/TimelineService.java`, `BE/timeline/api/TimelineTweetResponse.java` and `BE/timeline/api/TimelineController.java`; `BT/auth/OptionalAuthIT.java` now expects 200 from `/timeline`

**Checkpoint**: the timeline shows its first page.

---

## Phase 4: User Story 2 - Keep scrolling (P1)

**Goal**: keyset pagination without duplicates or gaps.

**Independent Test**: read all pages while inserting tweets; the result is the original list.

- [ ] T007 [US2] Failing `BT/timeline/TimelinePaginationIT.java`: US2 scenarios 1–5, including ties in `created_at`, inserts between pages, default 20, invalid `limit` (0, 51, text) and invalid cursors (garbage, impossible date)
- [ ] T008 [US2] Accept `cursor` and `limit` in `BE/timeline/api/TimelineController.java`, `BE/timeline/application/TimelineService.java` and `BE/timeline/infrastructure/TimelineRepository.java` with `PageLimit`, `CursorCodec` and `CursorPage`

**Checkpoint**: `getTimeline` fulfils the contract.

---

## Phase 5: User Story 3 - Demo content with one command (P2)

**Goal**: a populated app with one command.

**Independent Test**: seed an empty database, sign in with the README credentials, and read more than one page.

- [ ] T009 [US3] Failing `BT/timeline/SeedIT.java`: US3 scenarios 1–5, running `scripts/seed.sql` against the migrated database
- [ ] T010 [US3] Write `scripts/seed.sql` (D1–D3, data-model.md "Demo data")
- [ ] T011 [US3] Write `scripts/seed.sh` per contracts/seed-command.md and check it against a real compose stack: twice in a row, started before the tables exist, and with `db` down
- [ ] T012 [US3] README.md, Seed section: command, demo credentials, what it loads (FR-011)

---

## Phase 6: Polish

- [ ] T013 [P] Write `specs/005-timeline-seed/review-notes.md`: authorization, migrations (none), files outside the lane, what to check
- [ ] T014 [P] Add the feature entry to `AI_WORKFLOW.md`
- [ ] T015 `cd backend && ./mvnw verify` green; check the query plan uses `tweets_author_created_idx` (R1) and note it in `specs/005-timeline-seed/research.md`

---

## Dependencies & Execution Order

T001 → T002 → US1 (T003 → T004, T005 → T006) → US2 (T007 → T008) → US3 (T009 → T010 → T011 → T012) → Polish.
US2 extends US1's files. US3 needs the timeline only for its scenario 3.

**Parallel**: T005 with T004; T013 with T014.

## Implementation Strategy

MVP is US1 + US2, which complete the endpoint; US3 makes it demonstrable.
