# Research — 007-frontend-shell

Product decisions are in [decisions.md](./decisions.md) (Q1–Q24, H1) and are not reopened here. This file resolves the
technical unknowns. Format: Decision · Rationale · Alternatives.

## R1 — Sign-in and registration inside the lock (Q4) 🔍

- **Decision:** the coordinator gains `login(credentials)` and `register(data)`. Each runs, inside its auth lock, the
  POST and, on success, `accept(response)`. Failures throw `ApiError`; they are never retried (XIII.1). `accept` stops
  being public, so no screen can open a session outside the lock. `docs/orca-lanes.md`, which tells this lane to call
  `session.accept`, is updated.
- **Rationale:** the lock must cover both the cookie (set by the response) and the in-memory token. A renewal in flight
  finishes first, so its 401 cannot delete the new cookie.
- **Alternatives:** wrapping `withAuthLock` in each form (easy to forget; components do not own session code).

## R2 — An old answer must not act on a new session (H1) 🔍

Two gaps in the 001-auth interceptor, unreachable until now because no screen could switch users:

1. A request of user A that gets a 401 is replayed with whatever token is current. If B signed in meanwhile, **A's
   write would be sent as B**.
2. A 401 on a replay calls `session.expire()` unconditionally, so a late answer can end a session opened after it.

- **Decision:** the interceptor stores the user id with each request. It replays only if the current user is the same
  one, otherwise it returns the original 401. `expire()` from a replay applies only if the token in memory is still
  the one the replay used.
- **Rationale:** it also covers a renewal that returns another user, possible because tabs share the cookie and
  sign-ins are not broadcast (001-Q18).
- **Alternatives:** aborting every request on user change (needs a registry of controllers for the same guarantee).

## R3 — Why a session ended (Q17, Q18, Q24) 🔍

- **Decision:** `onChange(user, reason)`: the second argument is set only when `user` is `null`, and is one of `logout`,
  `logout-elsewhere`, `expired`. A second argument keeps existing listeners compiling, so every commit builds.
  `AuthProvider` keeps `endedBy`, set only when leaving `authenticated`, and clears it on sign-in. A start-up 401
  leaves it `null`: there was no session on this tab.
- **Rationale:** a tab also hears its own broadcast (`broadcastLogout` opens its own channel). Ignoring endings when
  already anonymous keeps `logout` from being overwritten.
- **Alternatives:** inferring the reason in the screens from the URL (breaks with several tabs).

## R4 — Discarding data between users (Q5) 🔍

- **Decision:** on every change of `userId`, `AuthProvider` calls `queryClient.clear()` before publishing the new state,
  and renders its children under `key={userId ?? 'anonymous'}`. A renewal for the same user does neither.
- **Rationale:** `clear()` alone is not enough: a mounted component keeps observing its removed query and would show a
  late answer. The key remounts it, so it asks again as the new user.
- **Consequence:** local state of the page is lost when the user changes, including a half-written form on a public page
  when the session expires. Accepted: it belonged to the previous user. `LoginPage` and `RegisterPage` unmount on
  success, so they lose nothing.
- **Alternatives:** the user id in every query key (each lane would have to remember it).

## R5 — One 8-second limit for every session call (Q23) 🔍

- **Decision:** the coordinator and `logout` create one `AbortSignal.timeout(8000)` per call. It covers **waiting for the
  lock and the request**: `AuthLock` accepts a signal and passes it to `navigator.locks.request`. When the call fails and
  `signal.aborted` is true, it throws `AuthTimeoutError`, which extends `TypeError` (the project's shape for a network
  error) and carries `sent: boolean`. `formatApiError` needs no change; `RegisterPage` checks `sent` for its own message.
  The limit is an option of `createApi`, so tests use a short one.
- **Rationale:** every holder of the lock is bounded, so nobody waits on a call that never ends. Limiting only the
  request would let a second tab wait 8 s for the lock and 8 s more for its own renewal, over SC-003. Checked on
  2026-12-16: a timed-out `fetch` rejects with `TimeoutError` in Chromium and `AbortError` in WebKit, so the signal is
  tested, not the error's name. The lock rejects with `TimeoutError` in both. The signal also works through
  openapi-fetch in jsdom.
- A mid-use renewal that gives up keeps the session and returns the original 401, as any network failure does (001-Q17).
- Without Web Locks, the in-tab mutex checks the signal before running the callback and rejects the waiting caller when
  it fires.
- **Alternatives:** `Promise.race` with a timer (the shared promise stays in flight, so "Reintentar" would join it).

## R6 — Sign-out: immediate here, retried on the server (Q8, Q16) 🔍

- **Decision:** `logout()`:
  1. ends the local session and broadcasts at once, before any network call;
  2. inside **one** lock section, posts `/auth/logout` with up to two retries, using `shouldRetry` and `backoffDelay`
     (XIII.2, XIII.3), and broadcasts again before releasing it;
  3. if it still fails, `AuthProvider` sets `logoutFailed`, and `/login` shows the notice with "Reintentar".
- **Rationale:** today the tab waits for the server before signing out. Holding the lock through the retries is what
  prevents a late retry from revoking the session of whoever signs in next. The second broadcast reaches a tab that was
  starting up in between.
- The whole section, retries included, has the 8 s of R5. Signing out is idempotent, so aborting it is safe.
- **Alternatives:** TanStack `useMutation` with `idempotentMutationRetry` (each retry would take the lock again, with
  room for a sign-in in between).

## R7 — Forms (Q6, Q7, Q11, Q12, Q19)

- **Decision:** a `useForm` hook in `src/components/form/` holds values, errors, `submitting` and focus. Validators are
  pure functions in `src/auth/validation.ts`. Inputs are controlled and the form has `noValidate`, so the messages are
  ours. `TextField` and `PasswordField` own label, `aria-invalid` and `aria-describedby`.
- Email is checked with `^[^\s@]+@[^\s@]+$` and ≤ 254 characters; the server has the last word. Bytes are counted with
  `TextEncoder`. Email and display name are trimmed as the server does.
- `authErrors.ts` maps `(form, status, field)` to a Spanish text. Anything unmapped goes to `formatApiError`.
- **Alternatives:** native validation bubbles (browser's language, not tied to the field for our tests).

## R8 — Routing (Q3, Q8, Q13–Q15, Q24)

- **Decision:** a `SessionGate` around all routes shows the loader while `loading`. On `error` it shows "Reintentar",
  except on `/login` and `/register`. `ProtectedRoute` keeps only the redirect, and adds `next` unless `endedBy` is a
  sign-out. `GuestOnlyRoute` sends signed-in users to `afterSignIn(next)`.
- `afterSignIn(next)` is called while redirecting (Q15). It applies `safeNext` and returns `/` if the result is `/login`
  or `/register`, which removes the redirect loop.
- `logout` from the menu also navigates to `/login`, because the user may be on a public page (Q8).
- When a session expires, `SessionGate` navigates to `/login` with `next` once, from any page (Q24). It is an effect of the
  change, not a condition of the render: otherwise "back" or opening a public page would return to `/login` forever.

## R9 — Titles and layout (Q9, Q20, Q21)

- **Decision:** a `useDocumentTitle` hook. React 19 can render `<title>`, but the static one in `index.html` comes first
  and the browser uses the first.
- The user menu is a button with `aria-expanded` and a list, closed with Escape or by leaving it. It is not
  `role="menu"`, which would require arrow-key handling.

## R10 — Proxy (Q22)

- **Decision:** `proxy_connect_timeout 3s` in the `/api/` location of `frontend/nginx.conf`. It covers a stopped
  container, whose address does not answer. A server that accepts the connection and hangs is covered by R5 and R6.
- Checked by hand in quickstart.md: there is no automated test of nginx in the project.
