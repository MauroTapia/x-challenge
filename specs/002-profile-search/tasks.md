---
description: "Tasks for 002-profile-search"
---

# Tasks: Profile and user search

**Input**: `specs/002-profile-search/` — [plan.md](./plan.md), [spec.md](./spec.md), [decisions.md](./decisions.md),
[research.md](./research.md), [data-model.md](./data-model.md), [contracts/http-api.md](./contracts/http-api.md),
[quickstart.md](./quickstart.md)

**Tests**: REQUIRED (constitution II): written first and seen failing.

**Review**: tasks marked 🔍 (authorization, migration) were authorized in advance by the engineer: the agent does not
stop, and records each one in `review-notes.md` in the same commit.

**Commits**: each commit builds, ticks its tasks and is green; a test travels with the code that makes it pass.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: can run in parallel (different files, no dependency on an incomplete task)
- `BE/…` is `backend/src/main/java/com/xchallenge/…`; `BT/…` is `backend/src/test/java/com/xchallenge/…`

---

## Phase 1: Setup

No setup: module, contract, security and dependencies exist.

## Phase 2: Foundational

- [X] T001 [P] Base class `BT/users/UsersIntegrationTest.java`: creates users through `UserRepository`, inserts follows and tweets with SQL, issues bearers with `JwtService`, and deletes everything after each test

**Checkpoint**: the stories can start.

---

## Phase 3: User Story 1 - See a profile (P1) 🎯 MVP

**Goal**: public profile with counts and `followedByMe`. **Independent test**: `UserProfileIT`.

### Tests

- [X] T002 [US1] `BT/users/UserProfileIT.java` (failing): US1 scenarios 1–7; no email or password hash in the body (FR-011); `X-Request-Id` present; the `Location` returned by `POST /auth/register` answers 200 (XII.1, XII.2); the same `GET` twice gives the same answer (XII.5)

### Implementation

- [X] T003 [US1] `BE/users/domain/UserProfile.java` (data-model.md `UserProfile`) and `BE/users/infrastructure/UserQueries.java` with the profile query by username (research R1, R2)
- [X] T004 [US1] `BE/users/application/UserProfileService.java` (404 through `NotFoundException`), `BE/users/api/UserProfileResponse.java` and `GET /users/{username}` in `BE/users/api/UserController.java`, with `Viewer`

**Checkpoint**: any profile can be read.

---

## Phase 4: User Story 2 - See and edit my own profile (P1)

**Goal**: `GET` and `PATCH /users/me`. **Independent test**: `OwnProfileIT`.

### Tests

- [X] T005 [P] [US2] `BT/users/api/UpdateProfileRequestTest.java` (failing): trimming; limits in code points with emoji, at the limit and one over; blank name; NUL (data-model.md `UpdateProfileRequest.displayName`, `UpdateProfileRequest.bio`)
- [X] T006 [P] [US2] `BT/users/application/UserProfileServiceTest.java` (failing): no field → 400 without writing; no viewer or missing account → 401
- [X] T007 [US2] `BT/users/OwnProfileIT.java` (failing): US2 scenarios 1–9, the account that no longer exists, and an `id`/`username` in the body that changes nobody else (D10); `GET` and `PATCH` twice give the same answer (XII.5)

### Implementation

- [X] T008 [US2] 🔍 Own profile: query by id in `BE/users/infrastructure/UserQueries.java`, `ownProfile` in `BE/users/application/UserProfileService.java` and `GET /users/me` in `BE/users/api/UserController.java`; the id comes only from `Viewer`
- [X] T009 [US2] 🔍 Edit: `BE/users/api/UpdateProfileRequest.java` (data-model.md `UpdateProfileRequest.displayName`, `UpdateProfileRequest.bio`, `UpdateProfileRequest`), `updateProfile` in `BE/users/infrastructure/UserRepository.java` (research R3) and in `BE/users/application/UserProfileService.java`, `PATCH /users/me` in `BE/users/api/UserController.java`

**Checkpoint**: "me" can be read and edited.

---

## Phase 5: User Story 3 - Find users (P2)

**Goal**: search paged by cursor. **Independent test**: `UserSearchIT`.

### Tests

- [X] T010 [US3] `BT/shared/pagination/CursorCodecTest.java` (failing): a well-formed cursor with a date PostgreSQL cannot store → 400; then the fix in `BE/shared/pagination/CursorCodec.java`. Shared file: own commit (research R6)
- [ ] T011 [US3] `BT/users/UserSearchIT.java` (failing): US3 scenarios 1–8, NUL in `q`, default page size, no email or match by email (FR-011), the same `GET` twice gives the same answer (XII.5), and the index of T012 exists

### Implementation

- [ ] T012 [US3] 🔍 Migration `backend/src/main/resources/db/migration/V2026_12_16_0845__users_created_at_index.sql` (data-model.md "Migration")
- [ ] T013 [US3] Search query in `BE/users/infrastructure/UserQueries.java` (research R4), `BE/users/application/UserSearchService.java`, `BE/users/api/UserSummaryResponse.java` and `GET /users` in `BE/users/api/UserController.java` (data-model.md `SearchUsers.q`, `SearchUsers.limit`, `SearchUsers.cursor`)

**Checkpoint**: all stories work.

---

## Phase 6: Polish

- [ ] T014 Check the query plans on a table with many rows: profile and search use the indexes; note the result in `specs/002-profile-search/research.md`
- [ ] T015 Run `specs/002-profile-search/quickstart.md` against the running application
- [ ] T016 [P] Entry in `AI_WORKFLOW.md`
- [ ] T017 `./mvnw verify` green; complete `specs/002-profile-search/review-notes.md`; push the branch, no merge

---

## Dependencies & Execution Order

- T001 → every IT. US1 (T002–T004) → US2, which reuses its query, service and controller. US3 needs only T001 and the
  controller of T004.
- Inside a story: tests, then code. T010 goes before T011.
- Parallel: T005 and T006. The rest share `UserQueries`, `UserProfileService` or `UserController`.

## Implementation Strategy

US1 is the MVP; US2 and US3 add to it, each one green and usable when its phase ends.
