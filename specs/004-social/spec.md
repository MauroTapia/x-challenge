# Feature Specification: Social — follows and likes

**Feature Branch**: `004-social`

**Created**: 2026-12-16

**Status**: Ready for planning

**Input**: User description: "módulo social: POST y DELETE /users/{username}/follow, GET /users/{username}/followers y /following (paginados por cursor), y POST y DELETE /tweets/{id}/like, todo idempotente, según contracts/openapi.yaml"

Decisions referenced as **(Dn)** are recorded, with the discarded alternative, in [decisions.md](./decisions.md).

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Follow and unfollow a user (Priority: P1)

A signed-in user follows another user, and stops following them when they want.

**Why this priority**: Follows decide what the home timeline shows, and "follow" is a required flow of the challenge.

**Independent Test**: With two accounts, follow one from the other, repeat it, unfollow, repeat it; check after each
step whether the relation exists.

**Acceptance Scenarios**:

1. **Given** Ada does not follow Grace, **When** Ada follows Grace, **Then** it succeeds with no content and Ada follows
   Grace.
2. **Given** Ada already follows Grace, **When** she follows her again, **Then** the answer is the same, there is still
   one follow, and its original date is kept.
3. **Given** Ada follows Grace, **When** she unfollows her, **Then** it succeeds with no content and the follow is gone;
   Grace's own follow of Ada, if any, stays.
4. **Given** Ada does not follow Grace, **When** she unfollows her, **Then** the answer is the same as in scenario 3.
5. **Given** Ada is signed in, **When** she tries to follow herself, in any letter case, **Then** it is rejected as an
   invalid request and nothing is stored.
6. **Given** no account has that username, **When** Ada follows or unfollows it, **Then** she is told it does not exist.
7. **Given** a visitor without a session, **When** they follow or unfollow, **Then** they are asked to authenticate and
   nothing changes.
8. **Given** Ada does not follow Grace, **When** the same follow arrives several times at once, **Then** all succeed and
   there is one follow.

---

### User Story 2 - Like and unlike a tweet (Priority: P1)

A signed-in user likes a tweet, and takes the like back when they want.

**Why this priority**: Required by the challenge; the like counter of every tweet is computed from these records.

**Independent Test**: With an account and a tweet, like, repeat, unlike, repeat; check after each step whether the like
exists.

**Acceptance Scenarios**:

1. **Given** a tweet Ada does not like, **When** she likes it, **Then** it succeeds with no content and her like exists.
2. **Given** Ada already likes it, **When** she likes it again, **Then** the answer is the same and there is one like.
3. **Given** Ada likes it, **When** she unlikes it, **Then** it succeeds with no content, her like is gone and the likes
   of others stay.
4. **Given** Ada does not like it, **When** she unlikes it, **Then** the answer is the same as in scenario 3.
5. **Given** the tweet is Ada's own, **When** she likes it, **Then** it succeeds (D5).
6. **Given** a tweet that never existed or was deleted, **When** Ada likes or unlikes it, **Then** she is told it does
   not exist and nothing changes.
7. **Given** a visitor without a session, **When** they like or unlike, **Then** they are asked to authenticate and
   nothing changes.
8. **Given** a tweet Ada does not like, **When** the same like arrives several times at once, **Then** all succeed and
   there is one like.

---

### User Story 3 - See followers and following (Priority: P2)

Anyone, signed in or not, sees who follows a user and whom that user follows, most recent follow first, page by page.

**Why this priority**: Required on the profile, but it only has value once follows exist.

**Independent Test**: Create several follows with known dates and walk both lists to the end.

**Acceptance Scenarios**:

1. **Given** a user with followers, **When** anyone opens the followers list, **Then** they see id, username and display
   name of each one, most recent follow first.
2. **Given** a user who follows others, **When** anyone opens the following list, **Then** they see those users, most
   recent follow first.
3. **Given** more results than the page size, **When** the visitor walks the pages, **Then** every user appears once, in
   order, and the last page says there are no more.
4. **Given** a visitor between two pages, **When** new follows arrive or the last user seen is unfollowed, **Then** the
   next page has no duplicates and no gaps.
5. **Given** several follows with the same date, **When** the page boundary falls between them, **Then** none is
   repeated or lost.
6. **Given** a user without followers or without follows, **When** the list is opened, **Then** it is empty, not an error.
7. **Given** no account has that username, **When** either list is opened, **Then** the visitor is told it does not exist.
8. **Given** a page size outside 1–50 or a tampered cursor, **When** either list is asked for, **Then** it is rejected as
   an invalid request.
9. **Given** an expired or invalid credential, **When** either list is asked for, **Then** it is rejected as
   unauthenticated, so the client renews the session.

### Edge Cases

- A username in a different letter case names the same user (D4).
- A username or a tweet that is syntactically impossible: the username does not exist; the tweet id is an invalid
  request (D2).
- Unfollowing yourself: nothing to remove, so it succeeds (D3).
- A like on a tweet that is deleted later stays stored, but whoever shows tweets no longer shows or counts it.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Signed-in users MUST be able to follow and unfollow another user by username, whatever its letter case.
- **FR-002**: Repeating a follow or an unfollow, also at the same time, MUST leave the same state and give the same answer;
  a repeated follow keeps its original date.
- **FR-003**: The system MUST reject following yourself as an invalid request.
- **FR-004**: Signed-in users MUST be able to like and unlike any tweet that is not deleted.
- **FR-005**: Repeating a like or an unlike, also at the same time, MUST leave the same state and give the same answer.
- **FR-006**: The system MUST answer "not found" for an unknown user and for an unknown or deleted tweet.
- **FR-007**: Follow, unfollow, like and unlike MUST require a session and MUST act only on behalf of the session's user;
  no input can name another actor.
- **FR-008**: Anyone MUST be able to list the followers of a user and whom they follow, most recent follow first.
- **FR-009**: Lists MUST be paginated with an opaque cursor, 1 to 50 per page, 20 by default, without duplicates or gaps
  when data changes between pages.
- **FR-010**: Lists MUST expose only id, username and display name, never the email.
- **FR-011**: Invalid page size, cursor or tweet id MUST be rejected as an invalid request, in the common error format.

### Key Entities

- **Follow**: one user (follower) follows another (followee) since a date. At most one per pair; never to oneself.
- **Like**: one user likes one tweet since a date. At most one per pair.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 100 % of repeated or simultaneous follow, unfollow, like and unlike actions give the same answer as the
  first one and leave at most one record.
- **SC-002**: Walking a list to the end while follows are added shows 100 % of the users that were there at the start,
  each exactly once.
- **SC-003**: No action without a valid session changes a follow or a like.
- **SC-004**: Every acceptance scenario has an automated test.

## Assumptions

- Accounts, sessions and the identification of who is making a request come from 001-auth.
- Out of scope: counters and "followed/liked by me" marks (owned by 002, 003 and 005, which read these records), listing
  who liked a tweet, notifications, blocking, and any screen (D6).
- Tweets are created and deleted by 003-tweets, developed in parallel; here a tweet only needs to exist.
