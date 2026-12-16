# Feature Specification: Home timeline and demo seed

**Feature Branch**: `005-timeline-seed`

**Created**: 2026-12-16

**Status**: Draft

**Input**: User description: "005-timeline-seed: GET /timeline (tweets propios y de quienes sigo, fan-out on read, paginado por cursor, con likeCount y likedByMe) según contracts/openapi.yaml; y un seed idempotente con 10 o más usuarios con tweets, follows y likes cruzados, con el comando y las credenciales de ejemplo en el README."

Decisions referenced as **(Dn)** are in [decisions.md](./decisions.md).

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Read my home timeline (Priority: P1)

A signed-in user opens the home screen and sees their own tweets and those of the people they follow, newest first,
each with its author, its number of likes and whether they already liked it.

**Why this priority**: It is the main screen of the product and a required feature (RFC, story 5).

**Independent Test**: With one user who follows another and not a third, ask for the timeline: it has the first two
users' tweets in order and none of the third's.

**Acceptance Scenarios**:

1. **Given** a user who follows B and not C, and tweets by the three, **When** they open the timeline, **Then** they
   see their own tweets and B's, newest first, and none of C's.
2. **Given** D follows the user but the user does not follow D, **When** they open the timeline, **Then** D's tweets
   are not there.
3. **Given** a followed user's deleted tweet, **When** the timeline is read, **Then** that tweet is not there.
4. **Given** a tweet liked by two people, one of them the reader, and another liked only by someone else, **When** the
   timeline is read, **Then** the first shows 2 likes and "liked by me", the second 1 like and not "liked by me".
5. **Given** a user with no tweets who follows nobody, **When** they open the timeline, **Then** it is empty and there
   is no next page.
6. **Given** the user stops following B, **When** they read the timeline again, **Then** B's tweets are gone.
7. **Given** a visitor without a session, **When** they ask for the timeline, **Then** they are rejected as
   unauthenticated.

---

### User Story 2 - Keep scrolling (Priority: P1)

The user scrolls down and older tweets load page by page, with no tweet repeated or skipped, even if people keep
tweeting meanwhile.

**Why this priority**: Pagination is required by the enunciado, and the constitution (VI) asks for the proof.

**Independent Test**: Read all the pages with a small page size while inserting new tweets between pages; the result is
exactly the original list.

**Acceptance Scenarios**:

1. **Given** more tweets than the page size, some with the same timestamp, **When** all pages are read, **Then** every
   tweet appears exactly once and in order, and the last page has no next cursor.
2. **Given** the first page was read, **When** a new tweet is published and the second page is read, **Then** the second
   page neither repeats nor skips a tweet.
3. **Given** no page size, **When** the timeline is read, **Then** the page has at most 20 tweets.
4. **Given** a page size out of 1..50 or not a number, or a cursor that was tampered with, **When** the timeline is
   read, **Then** the request is rejected as invalid.
5. **Given** exactly as many tweets as the page size, **When** the timeline is read, **Then** there is no next cursor.

---

### User Story 3 - Load demo content with one command (Priority: P2)

Whoever evaluates the project runs one command from the Runbook and gets a populated app: people, tweets, follows and
likes, plus credentials to sign in and see a full timeline.

**Why this priority**: Required by the enunciado, but it is only worth something once there is a timeline to show.

**Independent Test**: On an empty database run the command, sign in with the documented credentials and open the
timeline: it has more than one page.

**Acceptance Scenarios**:

1. **Given** an empty database, **When** the seed runs, **Then** there are at least 10 users, each with tweets, at least
   one person they follow, one follower, and likes given and received.
2. **Given** the seed already ran, **When** it runs again, **Then** nothing is duplicated or changed.
3. **Given** the seed ran, **When** someone signs in with the README credentials, **Then** it works and their timeline
   has more than one default page.
4. **Given** someone already registered one of the demo usernames or emails, **When** the seed runs, **Then** it finishes,
   that account is untouched and no demo content is attributed to it.
5. **Given** a demo tweet was deleted in the app, **When** the seed runs again, **Then** it stays deleted.

### Edge Cases

- A cursor that decodes but carries an impossible date is an invalid cursor, not a server error (D5).
- A valid session whose user no longer exists sees an empty timeline.
- The seed started right after the stack waits for the tables to exist; if they never do, it fails with a clear message.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: The timeline MUST contain the reader's own tweets and those of the users they follow at the moment of
  reading, and nothing else.
- **FR-002**: It MUST exclude deleted tweets.
- **FR-003**: It MUST be ordered newest first, with a stable order among tweets with the same timestamp.
- **FR-004**: Each tweet MUST carry id, author (id, username, display name), content, creation time, number of likes and
  whether the reader likes it.
- **FR-005**: It MUST be paginated by an opaque cursor, 20 per page by default and 1 to 50 on request; the last page has
  no next cursor.
- **FR-006**: Paging MUST NOT repeat or skip tweets when new ones are published between pages.
- **FR-007**: An out-of-range or malformed page size, or an invalid cursor, MUST be rejected as a validation error.
- **FR-008**: Only an authenticated user can read a timeline, and only their own: whose it is comes from the session,
  never from the request.
- **FR-009**: One documented command MUST load at least 10 users with tweets, follows and likes among them.
- **FR-010**: The seed MUST be idempotent and MUST NOT modify or remove rows that already exist.
- **FR-011**: The README MUST document the command and the credentials of a demo user.

### Key Entities

- **Timeline tweet**: a tweet as its reader sees it: author, content, time, likes, liked by me. It is computed on read,
  nothing new is stored.
- **Demo data**: fixed set of users, tweets, follows and likes, recognisable by fixed ids.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Reading all pages returns 100 % of the eligible tweets exactly once, also with tweets published meanwhile.
- **SC-002**: A follow, an unfollow, a like or a deletion shows in the next read of the timeline.
- **SC-003**: From a running stack, one command and one sign-in are enough to see a timeline with more than one page.
- **SC-004**: Running the seed twice leaves the same data as running it once.

## Assumptions

- Publishing, deleting, following and liking belong to 003-tweets and 004-social; this feature only reads what they
  write.
- The contract already covers the operation; it does not change.
- Replies are a bonus out of this scope: the timeline neither creates nor treats them differently (D4).
- The demo data is for local evaluation, not for production: its password is public.
- No frontend work.
