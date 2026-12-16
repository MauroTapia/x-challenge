---
description: "Tasks for 004-social"
---

# Tasks: Social — follows and likes

**Input**: `specs/004-social/` — [plan.md](./plan.md), [spec.md](./spec.md), [decisions.md](./decisions.md),
[research.md](./research.md), [data-model.md](./data-model.md), [contracts/openapi-changes.md](./contracts/openapi-changes.md),
[quickstart.md](./quickstart.md)

**Tests**: REQUIRED (constitution II): written first and seen failing. Test and code that makes it pass go in the same
commit, with the task ticks, so every commit builds green.

**Review**: tasks marked 🔍 (authorization, migration) do not stop, by the engineer's instruction; each one gets its
entry in `specs/004-social/review-notes.md` in the same commit.

Paths: `BE/…` is `backend/src/main/java/com/xchallenge/…`; `BT/…` is `backend/src/test/java/com/xchallenge/…`.

## Phase 1: Setup — contract first

- [X] T001 Declare `'400'` on `getFollowers`, `getFollowing`, `like` and `unlike` in `contracts/openapi.yaml` per contracts/openapi-changes.md (D2); own `feat(api)` commit

## Phase 2: Foundational

- [X] T002 Test helper `BT/social/SocialFixtures.java`: creates users (with bearer), tweets, follows and likes with JDBC, reads them back, and deletes its own users (cascade)

## Phase 3: User Story 1 — Follow and unfollow a user (P1)

**Goal**: idempotent follow and unfollow. **Independent test**: `FollowIT`.

- [X] T003 [US1] Failing `BT/social/FollowIT.java`: US1 scenarios 1–8, unfollowing yourself (D3), and username in another case (D4); each write twice, 204 with empty body and `X-Request-Id`, contract validated
- [X] T004 [P] [US1] Failing `BT/social/api/FollowControllerTest.java`: an anonymous `Viewer` on follow and unfollow throws `UnauthorizedException` and never reaches the service (FR-007, R4)
- [X] T005 [US1] Entity `BE/social/domain/Follow.java` with `BE/social/domain/FollowId.java`, mapping data-model.md `Follow.followerId`, data-model.md `Follow.followeeId` and data-model.md `Follow.createdAt`
- [X] T006 [US1] `BE/social/infrastructure/FollowRepository.java`: insert (R1) and delete (R2)
- [X] T007 [US1] 🔍 `BE/social/application/FollowService.java` (404, self-follow 400, `Clock`) and `BE/social/api/FollowController.java` (actor only from `Viewer`); entry in `specs/004-social/review-notes.md`

**Checkpoint**: US1 works on its own.

## Phase 4: User Story 2 — Like and unlike a tweet (P1)

**Goal**: idempotent like and unlike. **Independent test**: `LikeIT`.

- [ ] T008 [US2] Failing `BT/social/LikeIT.java`: US2 scenarios 1–8, plus an id that is not a UUID → 400 (D2); each write twice, 204 with empty body and `X-Request-Id`, contract validated
- [ ] T009 [P] [US2] Failing `BT/social/api/LikeControllerTest.java`: an anonymous `Viewer` on like and unlike throws `UnauthorizedException` and never reaches the service (FR-007, R4)
- [ ] T010 [US2] Entity `BE/social/domain/Like.java` with `BE/social/domain/LikeId.java`, mapping data-model.md `Like.userId`, data-model.md `Like.tweetId` and data-model.md `Like.createdAt`
- [ ] T011 [US2] `BE/social/infrastructure/LikeRepository.java`: insert (R1), delete (R2) and a SELECT on `tweets` that ignores deleted ones
- [ ] T012 [US2] 🔍 `BE/social/application/LikeService.java` and `BE/social/api/LikeController.java` (actor only from `Viewer`); entry in `specs/004-social/review-notes.md`

**Checkpoint**: US2 works without US1.

## Phase 5: User Story 3 — See followers and following (P2)

**Goal**: both lists, paginated by cursor. **Independent test**: `FollowListIT`, with follows inserted by the fixtures.

- [ ] T013 [US3] Failing `BT/social/infrastructure/FollowSchemaIT.java`: both keyset indexes exist with the columns of data-model.md "Migration", and `follows_followee_idx` is gone
- [ ] T014 [US3] 🔍 Migration `backend/src/main/resources/db/migration/V2026_12_16_0845__follows_keyset_indexes.sql` per data-model.md "Migration" (D7); entry in `specs/004-social/review-notes.md`
- [ ] T015 [US3] Failing `BT/social/FollowListIT.java`: US3 scenarios 1–9, default page size of 20 (FR-009) and exactly the three `UserSummary` fields (FR-010), contract validated
- [ ] T021 [US3] A tampered cursor with a date PostgreSQL cannot store is a 400, not a 500 (FR-011): failing case in `BT/shared/pagination/CursorCodecTest.java`, then the fix in `BE/shared/pagination/CursorCodec.java`; own `fix(shared)` commit, outside the lane (D11)
- [ ] T016 [US3] Keyset queries in `BE/social/infrastructure/FollowRepository.java` with the projection `BE/social/infrastructure/FollowedUserRow.java` (R3, D8)
- [ ] T017 [US3] Lists in `BE/social/application/FollowService.java` (`readOnly`) and `BE/social/api/FollowController.java` with `BE/social/api/UserSummaryResponse.java`

**Checkpoint**: all stories work.

## Phase 6: Polish

- [ ] T018 Check that the tests prove something: break the guards by hand (conflict clause, deleted filter, cursor tiebreak, actor) and see them fail; record the results in `specs/004-social/review-notes.md`
- [ ] T019 Entry in `AI_WORKFLOW.md`
- [ ] T020 `./mvnw verify` green per `specs/004-social/quickstart.md`

## Dependencies

- T001 → T002 → stories. US1 and US2 are independent; US3 extends the US1 files (`FollowRepository`, `FollowService`,
  `FollowController`), so it goes after US1.
- Inside a story: failing tests → entity → repository → service and controller.
- T021 was added by `/speckit-analyze` (finding E1); it goes before T016.
- Parallel: T004 with T003; T009 with T008; US1 with US2 if two people worked on them.

## Implementation strategy

MVP is US1 (it feeds the timeline), then US2, then US3. One commit per story step, each with `./mvnw verify` green.
