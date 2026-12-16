# Feature Specification: Tweets

**Feature Branch**: `003-tweets`

**Created**: 2026-12-16

**Status**: Draft

**Input**: User description: "Módulo tweets: POST /tweets, GET /tweets/{id}, DELETE /tweets/{id} (borrado lógico, solo el autor, 403 si es ajeno) y GET /users/{username}/tweets (paginado por cursor), con likeCount y likedByMe, según contracts/openapi.yaml; los hilos de replies quedan afuera (bonus)."

Decisions referenced as **(Dn)** are recorded, with their discarded alternative, in [decisions.md](./decisions.md).

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Publish a tweet (Priority: P1)

A signed-in user writes a short text and publishes it. Anyone with its link can read it, signed in or not.

**Why this priority**: Tweets are the content of the product; lists, timeline and likes need them.

**Independent Test**: Publish a tweet, follow the location returned, and read the same tweet without signing in.

**Acceptance Scenarios**:

1. **Given** a signed-in user, **When** they publish a text of up to 280 characters, **Then** the tweet is created with
   them as author, zero likes and not liked by them, and the answer says where to read it.
2. **Given** a new tweet, **When** anyone opens its location, **Then** they get exactly what creation returned (D10).
3. **Given** a text with spaces around it, **When** it is published, **Then** it is stored trimmed, and inner line breaks
   are kept (D5).
4. **Given** a text that is missing, blank, or over 280 characters after trimming, **When** it is published, **Then** it
   is rejected as a validation error on `content` and nothing is stored.
5. **Given** a text of exactly 280 emoji, **When** it is published, **Then** it is accepted; with 281 it is rejected (D4).
6. **Given** a visitor without a session, **When** they try to publish, **Then** they are rejected as unauthenticated.
7. **Given** a tweet liked by two users, **When** one of them, another user and a visitor read it, **Then** all see two
   likes, and only the one who liked it sees it as liked.
8. **Given** an id of no tweet, **When** it is read, **Then** the answer is "not found".

---

### User Story 2 - Delete my own tweet (Priority: P1)

An author removes a tweet. It disappears for everyone. Nobody can remove someone else's tweet.

**Why this priority**: Required by the challenge, and the per-resource authorization rule it evaluates.

**Independent Test**: Publish as A; deleting as B is forbidden and the tweet stays; deleting as A succeeds and the tweet
is gone.

**Acceptance Scenarios**:

1. **Given** an author and their tweet, **When** they delete it, **Then** the answer is "no content", and the tweet is no
   longer found nor listed, though its record is kept.
2. **Given** someone else's tweet, **When** a user deletes it, **Then** the answer is "forbidden" and the tweet is still
   readable.
3. **Given** an author who already deleted a tweet, **When** they delete it again, **Then** the answer is again "no
   content" and the original deletion time is kept (D2).
4. **Given** an id of no tweet, or someone else's deleted tweet, **When** a user deletes it, **Then** the answer is "not
   found" (D3).
5. **Given** a visitor without a session, **When** they delete a tweet, **Then** they are rejected as unauthenticated and
   the tweet stays.

---

### User Story 3 - Read a user's tweets (Priority: P1)

Anyone opens a profile and scrolls through that user's tweets, newest first, page by page.

**Why this priority**: The profile page needs it, and it sets the pagination the timeline will follow.

**Independent Test**: Create more tweets than a page holds, walk the pages to the end, and get each tweet exactly once,
newest first.

**Acceptance Scenarios**:

1. **Given** a user with 5 tweets, **When** a visitor reads them 2 at a time, **Then** they get pages of 2, 2 and 1,
   newest first, with no "next" on the last one.
2. **Given** a reader on the first page, **When** the author publishes or deletes tweets before the next page is read,
   **Then** the following pages neither repeat nor skip any of the remaining tweets.
3. **Given** several tweets created at the same instant, **When** they are paged through, **Then** each appears exactly
   once.
4. **Given** deleted tweets and tweets of other users, **When** the list is read, **Then** none of them appear.
5. **Given** a signed-in viewer who liked some of the tweets, **When** they read the list, **Then** each tweet shows its
   like count and whether this viewer liked it; for a visitor, none is liked by them.
6. **Given** a username in any capitalisation, **When** the list is read, **Then** it is that user's; an unknown username
   is "not found", and a user with no tweets gives an empty page.
7. **Given** no page size, **When** the list is read, **Then** pages hold 20; a size outside 1–50 or a cursor that was
   tampered with is rejected as invalid (D7).

### Edge Cases

- An id that is not a valid identifier is rejected as invalid, on read and delete (D7).
- Text with a null character or broken Unicode is rejected as a validation error, never a server error (D6).
- A cursor that decodes to an impossible date is rejected as invalid, never a server error (D7).
- An expired or invalid credential on a public read is rejected as unauthenticated (001-auth, Q3).
- A valid credential of an account that no longer exists cannot publish: unauthenticated (D11).
- A reply reference sent when publishing is ignored (D12).

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Signed-in users MUST be able to publish a tweet of 1–280 characters, counted as Unicode characters after
  trimming (D4, D5).
- **FR-002**: Missing, blank, overlong or unstorable text MUST be rejected naming the field `content` (D6).
- **FR-003**: A successful creation MUST answer "created" with the tweet and the location where it can be read.
- **FR-004**: Anyone MUST be able to read one tweet by its id.
- **FR-005**: Every tweet shown MUST carry its author (id, username, display name), text, creation time, like count and
  whether the viewer liked it; the last is always false for visitors.
- **FR-006**: Only the author MUST be able to delete a tweet; anyone else gets "forbidden" and nothing changes.
- **FR-007**: Deletion MUST keep the record, hide the tweet from every read, and be repeatable by the author with the same
  answer and no further change (D2).
- **FR-008**: For anyone but its author, a deleted tweet MUST be indistinguishable from one that never existed (D3).
- **FR-009**: Anyone MUST be able to list a user's tweets newest first, in pages of 1–50 (20 by default), with an opaque
  cursor to the next page and none on the last.
- **FR-010**: Paging MUST NOT repeat or skip tweets when others are created or deleted meanwhile, or share an instant.
- **FR-011**: Publishing and deleting MUST require a valid session.
- **FR-012**: Publishing and deleting MUST be recorded in the log with tweet and user ids, never the text (D13).
- **FR-013**: Every answer MUST be one the API contract declares; the contract MUST be completed first where it misses the
  "invalid request" answer (D7).

### Key Entities

- **Tweet**: id, author, text, creation time, and deletion time once deleted. Belongs to this feature.
- **Like**: who liked which tweet. Only read here, to count and to know the viewer's; social (004) writes it.
- **User**: the author. Only read here.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 100 % of the acceptance scenarios above are covered by at least one automated test.
- **SC-002**: Walking any list to the end returns every remaining tweet exactly once, also with tweets created and deleted
  between pages.
- **SC-003**: No attempt to delete another user's tweet succeeds.
- **SC-004**: No malformed input in this feature produces a server error.
- **SC-005**: The work to load a page does not grow with the number of tweets on it: one lookup per page, not per tweet.

## Assumptions

- Out of scope: reply threads (bonus), giving likes (004-social), home timeline (005-timeline), editing tweets, images,
  and any screen.
- Sessions and the "who is looking" input come from 001-auth.
- Accounts cannot be deleted in the MVP.
