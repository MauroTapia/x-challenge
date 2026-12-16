# Feature Specification: Profile and user search

**Feature Branch**: `002-profile-search`

**Created**: 2026-12-16

**Status**: Draft

**Input**: User description: "Módulo users: GET /users/me, PATCH /users/me (displayName y bio), GET /users/{username}
(perfil público con followersCount, followingCount, tweetsCount y followedByMe) y GET /users?q= (búsqueda por nombre o
username, paginada por cursor), según contracts/openapi.yaml. Sin frontend."

Decisions taken while specifying are in [decisions.md](./decisions.md) (D1–D12).

## User Scenarios & Testing *(mandatory)*

### User Story 1 - See a profile (Priority: P1)

Anyone, signed in or not, opens the profile of a user by username and sees who they are (username, display name, bio,
join date), how many followers, followed accounts and tweets they have, and, when signed in, whether they already
follow that user.

**Why this priority**: every other screen links to a profile; follow and tweets lists hang from it.

**Independent Test**: create two users, follows and tweets; open one profile as a visitor and as the other user.

**Acceptance Scenarios**:

1. **Given** a user with 2 followers, 1 followed account and 3 tweets, **When** a visitor opens the profile, **Then** it
   shows username, display name, bio, join date, the counts 2, 1 and 3, and "followed by me" is false.
2. **Given** I am signed in and follow that user, **When** I open the profile, **Then** "followed by me" is true.
3. **Given** I am signed in and do not follow that user, even if they follow me, **When** I open the profile, **Then**
   "followed by me" is false.
4. **Given** the user deleted one of the 3 tweets, **When** anyone opens the profile, **Then** the tweet count is 2.
5. **Given** the username is `Ada_L`, **When** someone opens `ada_l`, **Then** the same profile opens, with the username
   as its owner typed it.
6. **Given** no user has that username, or it could never be a valid username, **When** someone opens it, **Then** the
   answer is "not found".
7. **Given** my session expired, **When** I open a profile with the expired credential, **Then** I am told to sign in
   again, not shown a wrong "followed by me".

---

### User Story 2 - See and edit my own profile (Priority: P1)

A signed-in user sees their own profile and changes their display name, their bio, or both.

**Why this priority**: required by the challenge ("puedo editar mi bio"); the app needs "me" on every screen.

**Independent Test**: sign in, read own profile, change the bio, read it again.

**Acceptance Scenarios**:

1. **Given** I am signed in, **When** I open my profile, **Then** I see the same data as my public profile, and
   "followed by me" is false.
2. **Given** I am signed in, **When** I change only my bio, **Then** the bio changes and the display name does not; and
   the other way round.
3. **Given** I am signed in, **When** I change both, **Then** I get back my updated profile, and everybody sees it.
4. **Given** I have a bio, **When** I save an empty bio, **Then** the bio is cleared.
5. **Given** I am signed in, **When** I save a name with spaces around it, **Then** it is stored without them.
6. **Given** I am signed in, **When** I send a blank name, a name over 50 characters, a bio over 160 characters or no
   field at all, **Then** it is rejected as invalid, an invalid field is named, and nothing changes.
7. **Given** I am not signed in, **When** I open or edit "my profile", **Then** I am told to sign in.
8. **Given** I edit my profile, **When** another user's profile is read, **Then** it has not changed: there is no way to
   address somebody else's profile for editing.
9. **Given** I send the same edit twice, **When** the second one arrives, **Then** the result is the same.

---

### User Story 3 - Find users (Priority: P2)

Anyone searches users by a fragment of their username or display name and pages through the results.

**Why this priority**: required by the challenge, but it needs profiles to lead to.

**Independent Test**: create users, search a fragment, walk all the pages.

**Acceptance Scenarios**:

1. **Given** users `ada_l` ("Ada Lovelace") and `grace` ("Grace Adams"), **When** someone searches `ADA`, **Then** both
   are found: one by username, the other by display name, whatever the case.
2. **Given** no match, **When** someone searches, **Then** the list is empty and there is no next page.
3. **Given** 5 matches and a page size of 2, **When** I follow the pages, **Then** I get 2, 2 and 1 users, newest account
   first, none repeated or missing, and the last page says there are no more.
4. **Given** I am on page 1, **When** a matching user signs up before I ask for page 2, **Then** page 2 repeats and
   skips nobody.
5. **Given** several accounts created at the same instant, **When** I follow the pages, **Then** none is repeated or
   missing.
6. **Given** a search with `_` or `%`, **When** it runs, **Then** those characters are matched literally.
7. **Given** a missing, blank or over-50-character text, a page size outside 1–50 or an altered cursor, **When** I
   search, **Then** it is rejected as invalid.
8. **Given** my session expired, **When** I search with the expired credential, **Then** I am told to sign in again.

### Edge Cases

- Emoji in a name or bio count as one character each, as in the contract's limits.
- A text with a NUL character, which the database cannot store, is rejected as invalid, not a server error.
- A signed-in user whose account no longer exists is told to sign in again when opening "my profile".
- A search matches user text only: never the email.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Anyone MUST be able to read a profile by username, ignoring case: id, username, display name, bio, creation
  time, follower, following and tweet counts, and "followed by me".
- **FR-002**: Counts MUST be computed when read, and MUST leave out deleted tweets.
- **FR-003**: "Followed by me" MUST be true only when the signed-in viewer follows that user; false for visitors and for
  one's own profile.
- **FR-004**: An unknown or impossible username MUST answer "not found".
- **FR-005**: A signed-in user MUST be able to read their own profile with the same data as FR-001.
- **FR-006**: A signed-in user MUST be able to change their display name (1–50 characters after trimming), their bio
  (0–160 after trimming) or both; a field that is not sent keeps its value.
- **FR-007**: An edit with an invalid field or with no field MUST be rejected whole, naming the invalid fields.
- **FR-008**: An edit MUST only ever apply to the account of the credential used; without one, or when the account no
  longer exists, the answer is "unauthenticated".
- **FR-009**: Anyone MUST be able to search users whose username or display name contains the text, ignoring case and
  matching it literally (1–50 characters, not blank).
- **FR-010**: Search results MUST be paged by cursor (1–50 per page, 20 by default), newest account first, with no
  duplicates or gaps when accounts are created between pages.
- **FR-011**: Neither profiles nor search results may expose an email or any credential data.
- **FR-012**: An invalid or expired credential MUST be rejected on the public operations too.

### Key Entities

- **User**: an account; here its public side: username, display name, bio, creation time.
- **Profile**: a user plus counts and "followed by me"; computed, never stored.
- **Follow** and **Tweet**: owned by other features; only read here, to count.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 100 % of the acceptance scenarios are covered by an automated test.
- **SC-002**: Walking all the pages of a search returns each matching user exactly once, also when accounts are created
  in between.
- **SC-003**: A profile edit is visible in the next read of that profile, by anyone.
- **SC-004**: Profiles and the first page of a search show up in under 1 second for the user.
- **SC-005**: No request, however malformed, produces a server error in these operations.

## Assumptions

- The API contract already describes the four operations; this feature does not change it.
- Sign-in, optional credentials on public operations and the error format exist (001-auth).
- Username and email cannot be changed. The avatar is a placeholder made by the client from the name (RFC).
- Screens are out of scope: they belong to the frontend lanes. Follower and following lists belong to 004-social, and a
  user's tweets to 003-tweets.
- Until those lanes merge, follows and tweets exist only as rows created by tests.
