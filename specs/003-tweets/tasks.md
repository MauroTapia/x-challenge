---
description: "Tasks for 003-tweets"
---

# Tasks: Tweets

**Input**: `specs/003-tweets/` — [plan.md](./plan.md), [spec.md](./spec.md), [decisions.md](./decisions.md),
[research.md](./research.md), [data-model.md](./data-model.md), [contracts/openapi-changes.md](./contracts/openapi-changes.md)

**Tests**: REQUIRED (constitution II): written first and seen failing.

**Review**: 🔍 marks authorization code. The engineer authorized writing it without stopping; each one is recorded in
`review-notes.md` with its file and what to look at.

**Every IT** (T007, T008, T015, T018) validates against the contract and asserts `X-Request-Id` on a success and on an error
response (Definition of Done).

**Commits**: one Conventional Commit per task or small group, each green; tasks are ticked in the commit that implements
them.

Paths: `BE/` = `backend/src/main/java/com/xchallenge/`, `BT/` = `backend/src/test/java/com/xchallenge/`.

## Phase 1: Setup — contract first

- [X] T001 Add the missing `400` responses to `contracts/openapi.yaml` per contracts/openapi-changes.md (D7, FR-013); commit `feat(api)`

## Phase 2: Foundational (shared files, separate commits)

- [X] T002 [P] Test first in `BT/shared/pagination/CursorCodecTest.java` (a cursor whose date PostgreSQL cannot hold is a `BadRequestException`), then the range check in `BE/shared/pagination/CursorCodec.java` (D14); commit `fix(shared)`
- [ ] T003 [P] Point the 404 case of `BT/shared/error/SpringMvcErrorsIT.java` at a route that still has no handler, and update the comment in `BT/auth/infrastructure/security/SecurityConfigIT.java` (D15); commit `test(shared)`

**Checkpoint**: `./mvnw verify` green.

## Phase 3: User Story 1 — Publish a tweet (P1) 🎯 MVP

**Goal**: create a tweet and read it at its location. **Independent test**: publish, follow `Location`, read it anonymously.

### Tests

- [ ] T004 [US1] `BT/tweets/TweetFixtures.java`: insert users, tweets (with instant and deletion) and likes by SQL; bearer for a user; clean up
- [ ] T005 [P] [US1] `BT/tweets/domain/TweetTest.java`: creation truncates the instant to microseconds (D10)
- [ ] T006 [P] [US1] `BT/tweets/api/CreateTweetRequestTest.java`: trimming, inner line breaks kept, null, blank, 280/281 letters and emoji, 280 plus spaces, null character, lone surrogate (D4–D6)
- [ ] T007 [P] [US1] `BT/tweets/CreateTweetIT.java`: 201 + `Location` + body equal to the following GET; 400 on `content` with nothing stored; 280 emoji; unstorable characters → 400; 401 anonymous; 401 for an unknown account (D11); `parentId` ignored (D12); log has ids and not the text (D13)
- [ ] T008 [P] [US1] `BT/tweets/GetTweetIT.java`: anonymous and signed-in reads with `likeCount`/`likedByMe` for a liker, another user and a visitor; called twice; 404 unknown; 400 malformed id; 401 invalid bearer

### Implementation

- [ ] T009 [P] [US1] Entity `BE/tweets/domain/Tweet.java` mapping data-model.md `Tweet.id`, data-model.md `Tweet.authorId`, data-model.md `Tweet.content`, data-model.md `Tweet.createdAt` and data-model.md `Tweet.deletedAt`, with `BE/tweets/infrastructure/TweetRepository.java`
- [ ] T010 [P] [US1] `BE/tweets/api/CreateTweetRequest.java` enforcing data-model.md `Tweet.content`, plus the characters rejected by D6, and `BE/tweets/api/TweetResponse.java`
- [ ] T011 [US1] `BE/tweets/application/TweetView.java` and `BE/tweets/infrastructure/TweetViewQueries.java` with the single read (research.md R1)
- [ ] T012 [US1] 🔍 `BE/tweets/application/TweetCommandService.java` (`create`) and `BE/tweets/application/TweetQueryService.java` (`get`, read-only)
- [ ] T013 [US1] 🔍 `BE/tweets/api/TweetController.java`: `POST /tweets` and `GET /tweets/{id}`, viewer from `Viewer`

**Checkpoint**: US1 tests green.

## Phase 4: User Story 2 — Delete my own tweet (P1)

**Goal**: soft delete by the author only. **Independent test**: 403 for another user and the tweet stays; 204 for the author and it is gone.

### Tests

- [ ] T014 [P] [US2] `BT/tweets/application/TweetCommandServiceTest.java` and `BT/tweets/domain/TweetTest.java`: the table of data-model.md "State transitions"; a second delete keeps the first `deletedAt`
- [ ] T015 [P] [US2] `BT/tweets/DeleteTweetIT.java`: 204 with empty body, row kept with `deleted_at`, then 404 on read; 403 and still readable; author twice → 204 twice and same `deleted_at`; 404 unknown and for someone else's deleted tweet; 400 malformed id; 401 anonymous and the tweet stays; log (D13)

### Implementation

- [ ] T016 [US2] 🔍 `delete` in `BE/tweets/domain/Tweet.java` (data-model.md `Tweet.deletedAt`) and in `BE/tweets/application/TweetCommandService.java`, with the author check (D2, D3)
- [ ] T017 [US2] `DELETE /tweets/{id}` in `BE/tweets/api/TweetController.java`

**Checkpoint**: US1 and US2 tests green.

## Phase 5: User Story 3 — Read a user's tweets (P1)

**Goal**: newest-first cursor pages. **Independent test**: walk every page and get each tweet once.

### Tests

- [ ] T018 [US3] `BT/tweets/UserTweetsIT.java`: pages 2+2+1 with null cursor at the end; create and delete between pages; equal instants; deleted and other users' tweets excluded; likes per viewer; username in other case, unknown → 404, empty page; called twice; default 20; limit 0, 51 and text → 400; tampered cursor and impossible date → 400; 401 invalid bearer; one tweets query per page whatever its size (SC-005)

### Implementation

- [ ] T019 [US3] Keyset list in `BE/tweets/infrastructure/TweetViewQueries.java` (research.md R2) and `listByAuthor` in `BE/tweets/application/TweetQueryService.java`
- [ ] T020 [US3] `GET /users/{username}/tweets` in `BE/tweets/api/TweetController.java`

**Checkpoint**: every story green.

## Phase 6: Polish

- [ ] T021 Check the author check, the `deleted_at` filter and the keyset by mutation (remove each, see a test fail) and that the list uses `tweets_author_created_idx`; note it in `specs/003-tweets/review-notes.md`
- [ ] T022 Complete `specs/003-tweets/review-notes.md` (authorization points, "no migrations") and add the entry to `AI_WORKFLOW.md`
- [ ] T023 `./mvnw verify` green from clean in `backend/`; push the branch; stop for review, no merge

## Dependencies & Execution Order

- T001 → Phase 2 → US1 → US2 and US3 → Polish. US2 and US3 both need US1 (entity, read query) and edit the same controller,
  so they run in sequence.
- Within a story: tests, seen red → entity and DTOs → services → controller.
- Parallel: T002/T003; T005–T008 after T004; T009/T010; T014/T015.

### Parallel Example: User Story 1

```text
T005 TweetTest · T006 CreateTweetRequestTest · T007 CreateTweetIT · T008 GetTweetIT
```

## Implementation Strategy

MVP is US1 (publish and read). US2 adds deletion, US3 the list; each one leaves the branch green.
