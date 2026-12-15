# Feature Specification: Authentication and minimal User

**Feature Branch**: `001-auth` (spec written on `docs/001-auth-spec`)

**Created**: 2026-12-14

**Status**: Draft

**Input**: User description: "001-auth: registro, login, refresh con rotación, logout y la entidad User mínima. Cubre XI.5 (no loguear secretos) y XIII.4 (un solo refresh compartido ante un 401), y la auth opcional en endpoints públicos (followedByMe, likedByMe). Todas las decisiones están en specs/001-auth/decisions.md (Q1–Q23)."

Every decision referenced as **(Qn)** is recorded, with its discarded alternative, in
[decisions.md](./decisions.md). This spec does not reopen them.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Create an account and start using the app (Priority: P1)

A visitor signs up with an email, a password, a username and a display name. The account is created and
they are signed in right away, without a separate login step.

**Why this priority**: Nothing else in the product (tweeting, following, liking, timeline) can be used without an
account. It is the entry point of the MVP.

**Independent Test**: Register a new account, then call a protected operation with the credential returned:
it succeeds. Register again with the same email or username: it is rejected with the field that clashes.

**Acceptance Scenarios**:

1. **Given** no account with that email or username, **When** a visitor registers with valid data, **Then** the
   account is created, the visitor is signed in, the response points to the new public profile, and it carries
   the user's id, username and display name (Q19).
2. **Given** an account with email `Ada@Example.com`, **When** someone registers with ` ada@example.com `,
   **Then** registration is rejected as a conflict on `email` (Q7, Q22).
3. **Given** an account with username `Ada_L`, **When** someone registers with `ada_l`, **Then** registration is
   rejected as a conflict on `username`; the original keeps its capitalisation (Q7).
4. **Given** both email and username are taken, **When** someone registers with them, **Then** the conflict
   reports both fields (Q22).
5. **Given** a password of 30 characters of 3 bytes each in UTF-8 (90 bytes, e.g. `€`), within the 72-character
   limit but over 72 bytes, **When** a visitor registers, **Then** it is rejected as a validation error on
   `password` (Q6).
6. **Given** a display name made only of spaces, **When** a visitor registers, **Then** it is rejected as a
   validation error on `displayName` (Q7).
7. **Given** two registrations with the same email arrive at the same time, **When** both are processed,
   **Then** exactly one account exists and the other request gets the same conflict response (Q22).

---

### User Story 2 - Sign in and sign out (Priority: P1)

A registered user signs in with email and password and later signs out. Signing out ends only the session on
that device and is safe to repeat.

**Why this priority**: Returning users need to get back in; signing out is part of the minimum flow the
challenge asks for (register → login → protected route → logout).

**Independent Test**: Sign in with valid credentials and call a protected operation; sign out; the session can
no longer be renewed. Signing out again still succeeds.

**Acceptance Scenarios**:

1. **Given** an account, **When** the user signs in with the right email (any capitalisation, surrounding spaces
   ignored) and password, **Then** they are signed in (Q7).
2. **Given** an unknown email, or a known email with a wrong password, **When** someone signs in, **Then** the
   response is identical in status and body ("Invalid email or password") and takes comparable time (Q5).
3. **Given** a signed-in user, **When** they sign out, **Then** their session on that device is ended, the
   session credential is removed from the browser, and the result is "no content" (Q2).
4. **Given** a user who already signed out, or whose short-lived credential has expired, **When** they sign out
   again, **Then** the result is still "no content", never an authentication error (Q2).
5. **Given** a user signed in on two devices, **When** they sign out on one, **Then** the other device stays
   signed in (Q9).
6. **Given** a user with the app open in several tabs, **When** they sign out in one tab, **Then** the other tabs
   switch to signed-out immediately (Q18).

---

### User Story 3 - Stay signed in without noticing (Priority: P1)

A signed-in user keeps using the app across page reloads and beyond the 15-minute lifetime of the short-lived
credential, without being asked to sign in again, as long as they come back within 7 days of their last
activity.

**Why this priority**: Without silent renewal the user would be thrown out every 15 minutes; with a naive
renewal, concurrent requests or tabs would log them out or trigger theft detection.

**Independent Test**: Sign in, wait until the short-lived credential expires (or force it), fire several
protected requests at once: exactly one renewal happens and every request succeeds.

**Acceptance Scenarios**:

1. **Given** a signed-in user, **When** they reload the page, **Then** the app renews the session before showing
   protected pages, shows a loading state meanwhile, and does not redirect to sign-in (Q13).
2. **Given** an expired short-lived credential, **When** three requests fail at the same time for being
   unauthenticated, **Then** a single renewal happens and each original request is replayed once and succeeds
   (XIII.4, Q16).
3. **Given** two tabs that both need a renewal at the same moment, **When** they renew, **Then** the renewals
   happen one after the other, both succeed, and no theft is detected (Q1).
4. **Given** a renewal that fails because the session is no longer valid, **When** it fails, **Then** the user
   becomes signed-out and is sent to sign-in with a return path to where they were (Q17).
5. **Given** a renewal that fails because the server is unreachable or errors, **When** it fails, **Then** the
   user stays signed in, the original request shows its error with its request id, and no redirect happens
   (Q17).
6. **Given** a replayed request that is rejected again as unauthenticated, **When** that happens, **Then** no
   second renewal is attempted and the session is cleared (Q16).
7. **Given** the return path `//evil.example` or `https://evil.example`, **When** the user signs in, **Then**
   they land on `/` instead (Q17).

---

### User Story 4 - Stolen session credentials stop working (Priority: P2)

If a renewal credential is used twice — the sign of a copy in someone else's hands — every session that came
from that sign-in is ended, and the event is recorded for the operator.

**Why this priority**: It limits the damage of a stolen credential to the window before the legitimate user's
next renewal. It is security hardening on top of the P1 flows.

**Independent Test**: Renew once with credential A (getting B); present A again: it is rejected and B no longer
works either; one warning is logged with the user id and session family id and no secret.

**Acceptance Scenarios**:

1. **Given** credential A was already exchanged for B, **When** A is presented again, **Then** it is rejected,
   every credential from that sign-in is ended, and one warning is recorded (Q1, Q23).
2. **Given** a credential that does not exist, **When** it is presented, **Then** it is rejected and nothing
   else happens (Q14).
3. **Given** an expired credential, **When** it is presented, **Then** it is rejected and is not renewed (Q14).
4. **Given** a credential that was ended by sign-out, **When** it is presented, **Then** it is rejected
   silently, with no theft warning (Q23).
5. **Given** two renewals with the same credential arrive at the same time, **When** both are processed,
   **Then** exactly one succeeds (Q14).

---

### User Story 5 - Public pages know who is looking (Priority: P2)

Profiles, tweets and user lists can be viewed without signing in. When a signed-in user views them, "I follow
this person" and "I liked this tweet" reflect that user.

**Why this priority**: `followedByMe` and `likedByMe` are part of the contract for features 002–005; this
feature provides the "who is looking" input they need.

**Independent Test**: Request a public resource with no credential (viewer is anonymous), with a valid one
(viewer is that user), and with an expired one (rejected as unauthenticated so the client renews).

**Acceptance Scenarios**:

1. **Given** no credential, **When** a public resource is requested, **Then** it is served to an anonymous viewer
   (Q3).
2. **Given** a valid credential, **When** a public resource is requested, **Then** the viewer is that user (Q3).
3. **Given** an invalid or expired credential, **When** a public resource is requested, **Then** it is rejected as
   unauthenticated, as on protected resources (Q3).

### Edge Cases

- Password between 8 characters and 72 bytes with multibyte characters: accepted only if ≤ 72 bytes (Q6).
- Email with surrounding spaces or mixed case: same account (Q7).
- Renewal response lost on the network: the next renewal counts as reuse and the user signs in again; accepted
  risk (Q14).
- Browser without the cross-tab lock (non-secure context, e.g. LAN IP over plain HTTP): renewals are coordinated
  only within the tab and a warning is printed once (Q15).
- Sign-out while a renewal is in flight in another tab: both are serialised by the same lock (Q23).
- Session left idle more than 7 days: renewal is rejected, user signs in again (Q9).
- Request id sent by the client is echoed in responses and errors (XI.7).

## Requirements *(mandatory)*

### Functional Requirements

**Registration**

- **FR-001**: Users MUST be able to register with email (≤ 254 chars, valid format), password (≥ 8 characters,
  ≤ 72 bytes UTF-8), username (3–15 of letters, digits, underscore) and display name (1–50 chars after
  trimming) (Q6, Q7).
- **FR-002**: The system MUST store email trimmed and lowercased, store the username as typed, and enforce
  case-insensitive uniqueness of both (Q7).
- **FR-003**: A successful registration MUST sign the user in and answer "created" with the location of the
  new public profile and the user's id, username and display name (Q19, XII).
- **FR-004**: A clash on email and/or username MUST answer "conflict" listing each clashing field; simultaneous
  registrations MUST produce the same answer (Q22).
- **FR-005**: Passwords MUST be stored only as a slow one-way hash (constitution IV).

**Sign-in and sign-out**

- **FR-006**: Users MUST be able to sign in with email and password; failures MUST be indistinguishable by
  status, body and timing between unknown email and wrong password (Q5).
- **FR-007**: A sign-in or registration MUST issue a short-lived access credential (15 min) and a renewal
  credential (7 days) kept by the browser in a form scripts cannot read (constitution IV, Q10).
- **FR-008**: Sign-out MUST end the current session only, remove the renewal credential from the browser, and
  answer "no content" whether or not a valid session was present (Q2, Q9).
- **FR-009**: Users MUST be able to hold several sessions at once (one per sign-in) (Q9).

**Renewal and theft detection**

- **FR-010**: Each renewal MUST exchange the renewal credential for a new one valid 7 days from that moment and
  issue a new access credential (Q9).
- **FR-011**: A renewal credential MUST be usable at most once, even under concurrent requests (Q14).
- **FR-012**: Presenting an unknown or expired renewal credential MUST be rejected without side effects (Q14).
- **FR-013**: Presenting a renewal credential that was already exchanged MUST end every session from the same
  sign-in and record a warning with user id and session family id (Q1, Q23).
- **FR-014**: Presenting a renewal credential ended by sign-out or by theft detection MUST be rejected with no
  warning (Q23).
- **FR-015**: The system MUST record, for each renewal credential, its session family and why it was ended
  (renewed, signed out, theft) — never both "ended" and "no reason", nor a reason without an end (Q23).

**Identifying the viewer**

- **FR-016**: Every request MUST be classified as anonymous (no credential), a known user (valid credential) or
  rejected (credential present but invalid or expired), on public and protected resources alike (Q3).
- **FR-017**: Other features MUST be able to know the viewer without depending on how authentication is
  implemented (Q4).

**Client session handling**

- **FR-018**: The web client MUST keep the access credential only in memory and renew the session on start-up
  before deciding whether the user is signed in, showing a loading state meanwhile (Q13).
- **FR-019**: On an unauthenticated rejection of a request that carried a credential (and is not itself a sign-in,
  registration, renewal or sign-out), the client MUST renew once — shared by all concurrent rejections — and
  replay each original request once (XIII.4, Q16).
- **FR-020**: Renewals and sign-outs MUST be serialised across tabs of the same browser; where that is not
  available, within the tab, with a one-time warning (Q1, Q15, Q23).
- **FR-021**: A rejected renewal MUST sign the user out and send them to sign-in with a return path; a
  network/server failure MUST NOT (Q17).
- **FR-022**: The return path MUST be accepted only if it starts with `/` and not `//`; otherwise `/` (Q17).
- **FR-023**: Signing out in one tab MUST sign out the other open tabs immediately (Q18).
- **FR-024**: Every client request MUST carry a fresh request id, and errors shown to the user MUST include the
  request id of the failure (XI.7).

**Logging and configuration**

- **FR-025**: Logs MUST NEVER contain passwords, emails, access or renewal credentials, or the values of
  authorization and cookie headers — even with verbose (debug) logging enabled (XI.5, Q12, Q21).
- **FR-026**: The system MUST log, at info level, registrations, successful sign-ins and sign-outs (with user id)
  and failed sign-ins (with no identifier); and at warning level, detected reuse (Q21).
- **FR-027**: The system MUST refuse to start with a signing secret shorter than 32 bytes; the example
  configuration MUST ship a long secret marked as development-only so a clean clone starts (Q8).
- **FR-028**: The "secure-only" attribute of the renewal credential MUST be on by default and switchable off by
  configuration for local or LAN access over plain HTTP (Q10, Q15).

**Contract**

- **FR-029**: The API contract MUST be updated before the code, in separate commits (constitution, Q2, Q3, Q10,
  Q19, Q22): sign-out authenticated by the renewal credential and always "no content"; public resources with
  optional authentication and the unauthenticated response; renewal credential attributes; the user in the
  authentication response reduced to id, username and display name; and the registration conflict listing
  fields.

### Key Entities

- **User**: an account. Id, email (unique, case-insensitive), username (unique, case-insensitive, shown as
  typed), display name, bio (empty for now), password hash, creation time. Owned by this feature in its minimal
  form; profile editing and counters belong to 002.
- **Session credential (refresh token)**: a renewal credential issued to one user. Stored only as a hash; has a
  session family (all credentials descending from one sign-in), an expiry, and — once ended — when and why
  (renewed, signed out, theft).
- **Viewer**: who is making a request — anonymous or a user id. Not stored; derived per request.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: A visitor goes from the sign-up form to a signed-in page in one submission, with no separate
  sign-in step.
- **SC-002**: A user who is active at least once every 7 days is never asked to sign in again, including across
  reloads and after the 15-minute credential lifetime.
- **SC-003**: With N (≥ 2) requests rejected at once for an expired credential, exactly 1 renewal happens and N
  requests succeed on replay.
- **SC-004**: Two tabs renewing at the same moment never trigger theft detection (0 false positives in the
  concurrency test).
- **SC-005**: After reuse of an exchanged credential, 100 % of the credentials from that sign-in are rejected.
- **SC-006**: With verbose logging on, a full register → sign-in → renew → sign-out run leaves 0 occurrences of the
  password, email, either credential, or authorization/cookie header values in the logs.
- **SC-007**: Sign-in failure responses for unknown email and wrong password are byte-identical except for the
  request id.
- **SC-008**: Signing out in one tab signs out the other open tabs immediately, without reloading them.
- **SC-009**: A clean clone starts with `cp .env.example .env && docker compose up` without editing secrets.

## Assumptions

- Sign-in/registration forms (screens) belong to the `frontend-shell` lane; this feature delivers the client
  session layer only (Q20).
- No email verification, password reset, rate limiting or lockout in the MVP; documented as known risks along
  with the sliding session with no absolute cap and the lost-renewal-response re-login (Q9, Q11, Q14).
- Expired session credentials are not purged in the MVP (Q9).
- Front-end and back-end are served from the same origin in dev and Docker; cross-origin settings still allow
  and expose the request id header (Q20).
- Profile counters, `followedByMe` and `likedByMe` values are computed by features 002–004 from the viewer this
  feature provides.
- The schema change (session family, end reason, consistency check) is a new migration reviewed line by line
  (constitution IV, VIII).
- Depends on constitution v1.1.0 (branch `chore/constitution-v1.1`, PR #1) for XI.5, XI.7 and XIII.4.
