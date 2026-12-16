# Feature Specification: Frontend shell — sign-in, registration and navigation

**Feature Branch**: `007-frontend-shell` (spec written on `docs/frontend-shell-spec`)

**Created**: 2026-12-16

**Status**: Draft

**Input**: User description: "007-frontend-shell: pantallas de login y registro, layout con navegación, menú de usuario con logout y página 404, sobre la capa de sesión de 001-auth. Todas las decisiones están en specs/007-frontend-shell/decisions.md (Q1–Q23)."

Every decision referenced as **(Qn)** is recorded, with its discarded alternative, in
[decisions.md](./decisions.md). This spec does not reopen them. "001-Qn" points to
[001-auth/decisions.md](../001-auth/decisions.md).

## Clarifications

### Session 2026-12-16

- Q: What happens when the session expires while the user is on a public page? → A: The same as on a protected page:
  they go to sign-in with the return path and "Tu sesión venció" (Q24).
- Q: Which session calls have a time limit? → A: All of them: start-up and mid-use renewals, sign-in, registration and
  sign-out give up after 8 seconds (Q23). If a registration gives up after being sent, the user is told the account
  may exist.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Create an account from the app (Priority: P1)

A visitor fills in a form with email, username, display name and password, and lands signed in on the page they
wanted to see.

**Why this priority**: Today accounts can only be created by calling the API by hand. Without this screen nobody
can use the product from a browser.

**Independent Test**: Open the registration page, submit valid data and land signed in; submit a taken email and
see which field clashes.

**Acceptance Scenarios**:

1. **Given** a visitor on the registration page, **When** they submit valid data, **Then** the account is created
   and they land signed in on the return path, or on the home page if there is none (Q14, Q15).
2. **Given** empty or invalid fields, **When** they submit, **Then** nothing is sent, each invalid field shows its own
   error in Spanish, and focus moves to the first one (Q6, Q11, Q12).
3. **Given** a submission that failed validation, **When** they correct a field, **Then** its error disappears
   while they type, without submitting again (Q11).
4. **Given** an email, a username, or both already taken, **When** they submit, **Then** every clashing field shows
   that it is in use, focus moves to the first one, and what they typed is kept (Q7).
5. **Given** a password of 30 characters that takes 90 bytes, **When** they submit, **Then** it is rejected on the
   password field before anything is sent (Q12).
6. **Given** a submission in progress, **When** they try to submit again, **Then** only one request is sent (Q6).
7. **Given** a registration that was sent and gets no answer in 8 seconds, **When** it gives up, **Then** the user sees
   "No sabemos si se creó tu cuenta. Probá iniciar sesión." with a link to sign in that keeps the return path (Q23).

---

### User Story 2 - Sign in from the app (Priority: P1)

A registered user signs in with email and password and returns to where they were going.

**Why this priority**: Returning users cannot get back in without it, and it is part of the minimum flow the
challenge asks for.

**Independent Test**: Open a protected page without a session, sign in, and land on that page; reload and stay in.

**Acceptance Scenarios**:

1. **Given** a registered user on the sign-in page, **When** they submit the right credentials, **Then** they land
   signed in on the return path, or on the home page if there is none (Q14).
2. **Given** wrong credentials, **When** they submit, **Then** they see "Email o contraseña incorrectos" without
   learning which one failed, the email is kept, the password is emptied and focus moves to it (Q7, Q19).
3. **Given** an empty field, **When** they submit, **Then** that field shows an error and nothing is sent; password
   rules are never mentioned (Q12).
4. **Given** a session renewal still in progress in this or another tab, **When** the user signs in, **Then** they
   stay signed in, whatever the renewal answers (Q4).
5. **Given** a user who signed in, **When** they reload the page, **Then** they are still signed in, on Safari too
   (Q10, 001-Q10).
6. **Given** a return path that points outside the site, **When** they sign in, **Then** they land on the home page
   (Q15, 001-Q17).
7. **Given** a user who is already signed in, **When** they open sign-in or registration, **Then** they are sent to
   the return path or the home page, and "back" does not return to the form (Q14).
8. **Given** a visitor with a return path on the sign-in page, **When** they follow the link to registration, or
   the other way round, **Then** the return path is kept (Q15).

---

### User Story 3 - Move around and sign out (Priority: P1)

A signed-in user sees who they are, moves between sections and signs out. Nothing of theirs is left for the next
person.

**Why this priority**: Signing out is part of the required flow, and leaving one user's data on screen for the next
one is a privacy failure.

**Independent Test**: Sign in as one user, sign out from the menu, sign in as another in the same tab, and see
nothing that belonged to the first.

**Acceptance Scenarios**:

1. **Given** a signed-in user, **When** any page of the app shows, **Then** the navigation offers home, search and
   their own profile, and a user menu shows their avatar, display name and username (Q9, Q20).
2. **Given** a signed-in user, **When** they choose to sign out, **Then** they are signed out with no confirmation and
   land on sign-in with no return path and no "session expired" message (Q8, Q9, Q17).
3. **Given** data loaded for one user, **When** the signed-in user changes or the session ends for any reason, in
   this tab or another, **Then** none of that data is shown or reused afterwards (Q5).
4. **Given** the server cannot be reached, **When** the user signs out, **Then** the tab is signed out, the sign-out
   is retried twice, and if it still fails the sign-in page says the session could not be closed on the server and
   offers to retry (Q16).
5. **Given** two tabs with the same user, **When** they sign out in one, **Then** the other goes to sign-in with no
   return path if it was on a protected page, or stays where it is as a visitor if the page is public (Q18).
6. **Given** a phone-sized screen, **When** the user navigates, **Then** the same sections are in a bottom bar and the
   user menu is in a top bar (Q9).

---

### User Story 4 - Browse without an account (Priority: P2)

A visitor opens a profile or the search page without signing in, and can join from there.

**Why this priority**: The API already serves these pages to anonymous visitors; hiding them behind sign-in removes
a way into the product. It is not needed to sign in or out.

**Independent Test**: Without a session, open a profile and the search page: both show. Open home: sign-in shows.

**Acceptance Scenarios**:

1. **Given** no session, **When** a visitor opens a profile or search, **Then** the page shows in the same layout,
   with search as the only section, and "Iniciar sesión" and "Crear cuenta" instead of the user menu (Q3, Q20).
2. **Given** a visitor on a public page, **When** they follow "Iniciar sesión" and sign in, **Then** they return to
   that page (Q15).
3. **Given** no session, **When** a visitor opens home, **Then** they go to sign-in with the return path and no
   "session expired" message (Q3, Q17).
4. **Given** an address that does not exist, **When** anyone opens it, **Then** a "not found" page shows inside the
   layout, with or without a session (Q21).

---

### User Story 5 - Understand what happened to my session (Priority: P2)

When the app is starting, the server is down or the session ended, the user is told so and has a way forward.

**Why this priority**: Without it the app looks broken: an endless loader, or a sign-in page that appears for no
reason. The happy path works without it.

**Independent Test**: Start the app with the server down and get a retry within seconds; let a session expire and
see the reason on the sign-in page.

**Acceptance Scenarios**:

1. **Given** the app is starting, **When** it does not know yet whether there is a session, **Then** every page shows
   a loading state that assistive technology announces (Q13).
2. **Given** the start-up renewal fails because the server is unreachable, errors, or does not answer within 8
   seconds, **When** that happens, **Then** the user sees the problem and a "Reintentar" action instead of being sent
   to sign in (Q13, Q23).
3. **Given** the same failure on the sign-in or registration page, **When** it happens, **Then** the form shows and can
   be used (Q13).
4. **Given** a user who was signed in on this tab, on a protected or a public page, **When** their session expires or is
   revoked, **Then** they go to sign-in, which shows "Tu sesión venció, volvé a entrar", and after signing in they
   return to where they were (Q17, Q24).
5. **Given** that user on sign-in, **When** they go back or open a public page instead, **Then** they can browse as a
   visitor and are not sent to sign-in again (Q24).
6. **Given** an unexpected failure when signing in or registering, **When** it happens, **Then** a message
   shows with the failure's request id if there is one, and what they typed is kept, except the sign-in password
   when the credentials were rejected (Q7, Q19).

### Edge Cases

- Password with multibyte characters within 72 bytes: accepted; over 72 bytes: rejected on the field (Q12).
- Display name made only of spaces: rejected as empty. Spaces around the email or display name are ignored, as the
  server does (001-Q7).
- The server rejects a field the form accepted: the error shows on that field, in Spanish, chosen by status and
  field name, never by the server's wording (Q7).
- The server reports a field the form does not have: it is treated as any other unexpected failure (Q7).
- Return path pointing to sign-in or registration itself: the user lands on the page that applies after signing in,
  never in a redirect loop.
- Sign-out from a public page: still goes to sign-in (Q8); only other tabs stay on their public page (Q18).
- Signing in as a different user while data of the previous one is still being requested: a late answer is not shown
  to the new user (Q5).
- Renewal that the server completes after the 8 seconds: the next one may require signing in again; accepted risk
  (Q23, 001-Q14).
- Registration that gives up while still waiting for another tab, before being sent: plain network error, since no
  account can exist (Q23).
- A request of one user that is rejected after another has signed in: it is never sent again as the second user (H1).
- Server down behind the production proxy: the failure arrives in about 3 seconds instead of 30 (Q22).

## Requirements *(mandatory)*

### Functional Requirements

**Forms**

- **FR-001**: Visitors MUST be able to register with email, username, display name and password, under the same limits
  as 001-auth FR-001, checked before sending (Q12).
- **FR-002**: Users MUST be able to sign in with email and password; the form MUST only require both to be present
  (Q12).
- **FR-003**: Forms MUST validate on submit and, after a failed submit, re-check each field in error as it changes
  (Q11).
- **FR-004**: Every field MUST have a visible label; every error MUST be programmatically tied to its field; after a
  failed submit, focus MUST move to the first field in error (Q6).
- **FR-005**: While a form is being sent, its submit action MUST be disabled and say so (Q6).
- **FR-006**: Password fields MUST offer an accessible show/hide action that never submits the form, and fields MUST be
  recognisable by password managers as existing or new credentials. The password MUST NOT be asked twice (Q19).
- **FR-007**: Known failures MUST show in Spanish, chosen by status and field name, never by the server's message
  text. For any other failure the server's text is the last resort, shown with its request id when there is one; with
  no server text, a generic message in Spanish (Q7).

**Session**

- **FR-008**: Signing in and registering MUST be serialised with renewals and sign-outs across tabs, so a late answer
  from a renewal cannot end a session just opened (Q4).
- **FR-009**: All data loaded for a user MUST be discarded whenever the session's user changes, including when the
  session ends in another tab (Q5).
- **FR-010**: The app MUST distinguish why a session ended: signed out here, signed out in another tab, or expired
  (Q17, Q18). An expired session MUST lead to sign-in once, from any page, with the return path (Q24).
- **FR-011**: Renewals, sign-ins, registrations and sign-outs MUST each give up after 8 seconds, counting the wait for
  other tabs and any retries, and be treated as a network failure. A registration that was already sent MUST instead
  say that the account may exist (Q23).
- **FR-012**: A failed sign-out MUST be retried automatically at most twice; if it still fails, the user MUST be told
  the session may still be open on the server and be able to retry (Q16).
- **FR-022**: A request MUST NOT be sent again on behalf of a user other than the one who made it (H1).

**Navigation**

- **FR-013**: Home MUST require a session. Profiles, search and the not-found page MUST NOT (Q3, Q21).
- **FR-014**: Every page MUST wait for the start-up renewal, showing a loading state; on a network or server failure it
  MUST offer to retry, except sign-in and registration, which MUST show their form (Q13).
- **FR-015**: Opening a protected page without a session MUST lead to sign-in with a return path; a voluntary sign-out
  MUST NOT leave one, in this tab or others (Q8, Q18).
- **FR-016**: The return path MUST survive moving between sign-in and registration, and MUST be validated at the moment
  of redirecting, under the rule of 001-auth FR-022 (Q15).
- **FR-017**: Sign-in and registration MUST redirect a signed-in user, replacing the history entry (Q14).
- **FR-018**: Signed-in users MUST see home, search, their profile and the user menu with sign-out; visitors MUST see
  search and the links to sign in and register (Q9, Q20).
- **FR-019**: The layout MUST be usable from 320 px wide: bottom bar and top user menu on phones, sidebar from tablet
  up (Q9).
- **FR-020**: Every page MUST set its own document title. The look MUST be the product's own, with no third-party logo
  or brand (Q21).

**Serving**

- **FR-021**: The production proxy MUST report an unreachable server within about 3 seconds (Q22).

### Key Entities

- **Session state**: whether the app is starting, signed in (and as whom), anonymous, or unable to tell; and, once a
  session ends, why (signed out here, signed out elsewhere, expired). Kept only in memory.
- **Return path**: where to go after signing in. Always inside the site.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: A visitor goes from opening the app to being signed in with a new account using only the screens, in a
  single submission and under 1 minute.
- **SC-002**: After a sign-out and a sign-in as another user in the same tab, 0 items loaded for the first user are
  shown to the second.
- **SC-003**: With the server unreachable, every page offers a way forward within 10 seconds of opening.
- **SC-004**: Signing in while a renewal is in progress leaves the user signed in 100 % of the time in the concurrency
  test.
- **SC-005**: Both forms can be completed and corrected with the keyboard alone, and every field and error is found by
  its label.
- **SC-006**: 100 % of return paths that leave the site end on the home page.
- **SC-007**: On Safari, a user who signs in on the local stack is still signed in after a reload.
- **SC-008**: Everything in the layout is reachable at 320 px wide with no horizontal scrolling.

## Assumptions

- Home, search and profile contents are placeholders here; `frontend-features` replaces them (Q1).
- Password recovery, "remember me" and email verification are out of scope (Q1, 001-Q11).
- The API contract does not change: registration, sign-in, renewal and sign-out already exist.
- The session layer built by 001-auth (`src/api/session`, `src/auth`) is extended here. Those changes are session code
  and are reviewed line by line (constitution IV).
- The full end-to-end flow is automated by `006-e2e-auth`; this feature keeps the current end-to-end tests green (Q10).
- SC-007 is checked by hand on Safari by the engineer, and by its engine in CI.
- Depends on PR #3 (local stack without the secure-only attribute, WebKit in CI).
