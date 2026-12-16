---
description: "Tasks for 007-frontend-shell"
---

# Tasks: Frontend shell — sign-in, registration and navigation

**Input**: `specs/007-frontend-shell/` — [plan.md](./plan.md), [spec.md](./spec.md), [decisions.md](./decisions.md),
[research.md](./research.md), [data-model.md](./data-model.md), [contracts/ui-session.md](./contracts/ui-session.md),
[quickstart.md](./quickstart.md)

**Tests**: REQUIRED (constitution II). Every test is written first and seen failing. Forms are queried with
`getByLabelText` (Q6).

**Review**: tasks marked 🔍 are session code (constitution IV): stop and show the diff before committing.

**Commits**: one Conventional Commit per task or small group, with its tick in this file. Each one builds and leaves
`npm test` green. Files written by 001-auth, `frontend/nginx.conf` and `docs/` go in their own commits, named in the PR.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: can run in parallel (different files, no dependency on an incomplete task)
- Paths: `frontend/src/…` is abbreviated `FE/…`

---

## Phase 1: Setup

- [X] T001 Extend `FE/test/authServer.ts` with `POST /auth/login`, `/auth/register` and `/auth/logout` on the same rotation state: several users, configurable failures (401, 409 with `errors[]`, 400, 5xx, network), and answers that can be held and released by the test

---

## Phase 2: Foundational — session layer 🔍 and routing

**⚠️ No user story starts before this phase is done.**

- [X] T002 🔍 Test first in `FE/api/session/withAuthLock.test.ts` (an aborted signal rejects a caller waiting for the lock and its callback never runs, with Web Locks and with the in-tab mutex; the next caller still gets the lock), then the optional signal in `FE/api/session/withAuthLock.ts` (research.md R5)
- [X] T003 🔍 Test first in `FE/api/session/refreshCoordinator.test.ts` (a request that never answers, and a lock that is never released, both reject with `AuthTimeoutError` at the limit, with the right `sent`; also when `fetch` rejects with `AbortError` as WebKit does; a retry makes a new request; a mid-use renewal that gives up keeps the session and returns the original 401), then `FE/api/session/authTimeout.ts` and the limit in `FE/api/session/refreshCoordinator.ts` and `createApi` (research.md R5, Q23)
- [X] T004 🔍 Test first in `FE/api/session/refreshCoordinator.test.ts` (`onChange(user, reason)`: endings carry `expired`; sign-ins carry the user and no reason), then `FE/api/session/refreshCoordinator.ts` per data-model.md "Session state" `endedBy`; existing listeners keep compiling (R3)
- [X] T005 🔍 Test first in `FE/api/session/login.test.ts` (a renewal in flight that answers 401 after the form was sent leaves the user signed in, same tab and two tabs; a failure throws `ApiError` and opens no session; one request, never retried; both give up at the limit, `sent` false while waiting for the lock), then `login` and `register` in `FE/api/session/refreshCoordinator.ts`, with `accept` no longer public (R1, R5, Q4, Q23)
- [X] T006 🔍 Test first in `FE/api/client.test.ts` (**A → B**: a POST by A answered 401 after B signed in is not sent again; a renewal that returns B does not replay A's request; A → A still replays; a late 401 on a replay does not end a newer session), then `createAuthMiddleware` in `FE/api/client.ts`: each request keeps the user id it left with (H1, R2)
- [X] T007 🔍 Test first in `FE/api/session/logout.test.ts` (the session ends locally and is broadcast before the server answers; 503 twice then 204 → three requests, one lock section; a sign-in queued meanwhile survives; no retry on 500; gives up after 8 s in total), then `FE/api/session/logout.ts` with an injected delay (R6, Q16)
- [X] T008 🔍 Test first in `FE/auth/AuthProvider.test.tsx` (`endedBy` in its four values; own broadcast does not change it; `logoutFailed` set and cleared), then `FE/auth/authContext.ts` and `FE/auth/AuthProvider.tsx` per contracts/ui-session.md `useAuth()` (R3, R5, R6)
- [X] T009 🔍 Test first in `FE/auth/AuthProvider.test.tsx` (cached data is gone and the page remounts when the user changes, when the session expires and when another tab signs out; a late answer for A is not shown to B; a renewal for the same user keeps both), then `queryClient.clear()` and the key in `FE/auth/AuthProvider.tsx` (R4, Q5)
- [X] T010 [P] Test first in `FE/api/session/afterSignIn.test.ts` (external paths, `/login`, `/register` and nested ones → `/`; a valid path with its query is kept), then `FE/api/session/afterSignIn.ts` (R8, Q15)
- [X] T011 Test first in `FE/auth/SessionGate.test.tsx` and `FE/auth/ProtectedRoute.test.tsx` (loader with `role="status"` on every route; "Reintentar" on `error` except `/login` and `/register`; an expired session goes to `/login` with `next` from a protected and a public page, once: "back" and public pages work afterwards; `next` with no session, none after a logout here or elsewhere), then `FE/auth/SessionGate.tsx` and `FE/auth/ProtectedRoute.tsx` (R8, Q8, Q13, Q18, Q24)
- [X] T012 [P] Test first in `FE/auth/GuestOnlyRoute.test.tsx` (a signed-in user goes to `afterSignIn(next)` and "back" does not return), then `FE/auth/GuestOnlyRoute.tsx` (Q14)
- [X] T013 [P] Test first in `FE/components/form/TextField.test.tsx` and `PasswordField.test.tsx` (label, `aria-invalid`, `aria-describedby`; the show/hide button is `type="button"` with `aria-label` and `aria-pressed` and does not submit), then `FE/components/form/TextField.tsx` and `FE/components/form/PasswordField.tsx` (Q6, Q19)
- [X] T014 [P] Test first in `FE/components/form/useForm.test.tsx` (validates on submit; then re-checks only fields in error while typing; focus on the first error, also for errors set by the server; disabled while sending; a double submit sends once), then `FE/components/form/useForm.ts` (R7, Q11)
- [X] T015 [P] Test first in `FE/auth/authErrors.test.ts` (each row of data-model.md "Messages by status and field"; an unknown field and an unexpected status fall back to `formatApiError`; the server's message text is never read for mapped cases), then `FE/auth/authErrors.ts` (Q7)
- [X] T016 [P] Test first in `FE/components/useDocumentTitle.test.tsx`, then `FE/components/useDocumentTitle.ts` (R9, Q21)

**Checkpoint**: session layer and guards ready; no screen has changed yet.

---

## Phase 3: User Story 1 — Create an account from the app (P1) 🎯 MVP

**Goal**: a visitor registers and lands signed in. **Independent test**: register from the form; repeat with a taken
email and see the field.

- [X] T017 [P] [US1] Test first in `FE/auth/validation.test.ts` (limits and one past each limit, 30 three-byte characters, a display name of spaces), then the registration rules in `FE/auth/validation.ts`, implementing data-model.md `Registration.email`, data-model.md `Registration.username`, data-model.md `Registration.displayName` and data-model.md `Registration.password` (Q12)
- [X] T018 [US1] `FE/pages/RegisterPage.test.tsx` (failing): US1 scenarios 1–7 (7: sent and timed out → "No sabemos si se creó tu cuenta. Probá iniciar sesión."; timed out before being sent → network error), `next` honoured and validated on landing, `autocomplete` values, the link to `/login` keeps `next`, an unexpected failure shows its request id and keeps the fields
- [X] T019 [US1] `FE/pages/RegisterPage.tsx` and its route in `FE/App.tsx`

**Checkpoint**: an account can be created from the browser.

---

## Phase 4: User Story 2 — Sign in from the app (P1)

**Goal**: a registered user signs in and returns to where they were going. **Independent test**: open `/` without a
session, sign in, land on `/`, reload.

- [X] T020 [P] [US2] Test first in `FE/auth/validation.test.ts`, then the sign-in rules in `FE/auth/validation.ts`, implementing data-model.md `Sign-in.email` and data-model.md `Sign-in.password`
- [X] T021 [US2] `FE/pages/LoginPage.test.tsx` (failing): US2 scenarios 1–3 and 6–8 (4 is T005; 5, the reload, is `frontend/e2e/session.spec.ts`, also on WebKit), `autocomplete` values, after a 401 the email is kept and the empty password has focus, the form works when the start-up renewal failed (US5 scenario 3), an unexpected failure shows its request id (US5 scenario 6)
- [X] T022 [US2] `FE/pages/LoginPage.tsx` and its route in `FE/App.tsx`

**Checkpoint**: register, sign in and reload work in the browser.

---

## Phase 5: User Story 3 — Move around and sign out (P1)

**Goal**: navigation, user menu and a sign-out that leaves nothing behind. **Independent test**: sign in as A, sign out,
sign in as B, see nothing of A.

- [X] T023 [P] [US3] Test first in `FE/components/UserMenu.test.tsx` (avatar, name, @username; `aria-expanded`; Escape closes and returns focus; sign-out goes to `/login` with no `next`, also from a public page), then `FE/components/UserMenu.tsx` (Q8, Q9)
- [X] T024 [US3] Test first in `FE/components/Layout.test.tsx` (sections for a signed-in user, the current one marked, profile points to `/u/<username>`), then `FE/components/Navigation.tsx` and `FE/components/Layout.tsx` with sidebar, bottom bar and top bar (Q9, Q20)
- [X] T025 [US3] `frontend/e2e/layout.spec.ts`: at 320 px wide and signed in, on Chromium and WebKit, the bottom bar is visible, the sidebar is hidden, and `scrollWidth <= innerWidth`; the last check also on `/login` and `/register`; seen failing with a fixed-width element (FR-019, SC-008). File of lane 006: own commit
- [X] T026 [US3] Test first in `FE/auth/SessionNotice.test.tsx` (failed sign-out notice with "Reintentar"; it goes away on success and on sign-in), then `FE/auth/SessionNotice.tsx` and its place in `FE/pages/LoginPage.tsx` (Q16)
- [X] T027 [US3] `FE/App.test.tsx`: US3 scenarios 3 and 5 through the whole app (A → sign-out → B sees nothing of A; another tab on a protected and on a public page)

**Checkpoint**: the required flow works in the browser from end to end.

---

## Phase 6: User Story 4 — Browse without an account (P2)

**Goal**: profile, search and not-found are public. **Independent test**: open them without a session; `/` asks to sign in.

- [X] T028 [US4] `FE/App.test.tsx` (failing): US4 scenarios 1–4
- [X] T029 [US4] Public routes in `FE/App.tsx`, visitor links with `next` in `FE/components/Layout.tsx` and `FE/components/Navigation.tsx`, and `FE/pages/NotFoundPage.tsx` (Q3, Q15, Q20, Q21)

**Checkpoint**: visitors can browse and join.

---

## Phase 7: User Story 5 — Understand what happened to my session (P2)

**Goal**: expired sessions and a server that is down are explained. **Independent test**: expire a session and see why;
start with the server down and get a retry.

- [ ] T030 [US5] `FE/auth/SessionNotice.test.tsx` and `FE/App.test.tsx` (failing): US5 scenarios 2, 4 and 5 through the whole app; no message on a direct visit or after a logout, here or elsewhere
- [ ] T031 [US5] Expired message in `FE/auth/SessionNotice.tsx`, shown in `FE/pages/LoginPage.tsx` (Q17, Q24)

**Checkpoint**: all five stories green.

---

## Phase 8: Polish & cross-cutting

- [ ] T032 [P] `proxy_connect_timeout 3s` in `frontend/nginx.conf` (R10, Q22); own commit
- [ ] T033 [P] `docs/orca-lanes.md`: screens use `useAuth().login` and `register`, not `session.accept`; point to contracts/ui-session.md; own commit
- [ ] T034 Definition of Done: `npm test`, `npm run lint`, `npm run format:check`, `npm run typecheck`, `npm run check:api`, `npm run build`, and `npm run e2e` on the three projects against the real stack
- [ ] T035 Run quickstart.md "By hand" and record the results in the PR
- [ ] T036 **Engineer**: quickstart.md "Safari" on Safari itself (Q10, SC-007)
- [ ] T037 `AI_WORKFLOW.md` entry for 007-frontend-shell

---

## Dependencies & execution order

- **Phase 1 → Phase 2 → stories → Polish.**
- Phase 2: T002 → T003 → T004 → T005 (same files), T005 → T006; T004 → T007; T003–T007 → T008 → T009; T008 and T010 →
  T011 and T012. T010 and T013–T016 can start at once.
- **US1** and **US2** need only Phase 2; they share `App.tsx` and `validation.ts`, so do them in order.
- **US3** needs US2 (the notice lives on `/login`). **US4** needs US3 (layout). **US5** needs US3 (notice) and US4
  (public pages).

```
Setup ─▶ Session layer + routing ─▶ US1 ─▶ US2 ─▶ US3 ─▶ US4 ─▶ US5 ─▶ Polish
```

## Parallel examples

- **Phase 2**: T010 ∥ T013 ∥ T014 ∥ T015 ∥ T016, next to the 🔍 chain.
- **US1**: T017 next to T018. **US3**: T023 before or next to T024. **Polish**: T032 ∥ T033.

## Implementation strategy

1. **MVP = Phases 1–5** (US1–US3, all P1): the flow the challenge asks for, from the screens.
2. US4 and US5 next. Both unblock nothing else, so `frontend-features` can start after Phase 6.
3. Phase 2 stops at every 🔍 (T002–T009).
