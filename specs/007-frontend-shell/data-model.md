# Data model — 007-frontend-shell

No database, migration or API contract change. This is client state, in memory only.

## Session state (`AuthProvider`)

| Field | Values | Rule |
|---|---|---|
| `status` | `loading`, `authenticated`, `anonymous`, `error` | unchanged from 001-auth |
| `user` | `UserSummary` or `null` | non-null only when `authenticated` |
| `error` | the failure or `null` | non-null only when `error` |
| `endedBy` | `logout`, `logout-elsewhere`, `expired`, `null` | set only when leaving `authenticated`; cleared on sign-in |
| `logoutFailed` | boolean | true when the server sign-out failed after its retries; cleared on a successful retry or a sign-in |

```
            200                          sign-out here ───────▶ anonymous (logout)
 loading ─────────▶ authenticated ─────  broadcast ───────────▶ anonymous (logout-elsewhere)
   │  │                  ▲               renewal or replay 401 ▶ anonymous (expired)
   │  │ 401              │ sign-in / register
   │  └─────────▶ anonymous (null)
   │ network, 5xx, 8 s                     Reintentar
   └─────────────────▶ error ───────────────────────────▶ loading
```

- From `error`, `/login` and `/register` can also go to `authenticated`.
- `expired` also sends the user to `/login` with `next`, once (research.md R8).
- Every change of `user.id` clears the cached data and remounts the pages (research.md R4).

## Forms

| Form | Field | Rule before sending | `autocomplete` |
|---|---|---|---|
| Sign-in | email | not empty | `email` |
| | password | not empty | `current-password` |
| Registration | email | trimmed, `x@y`, ≤ 254 | `email` |
| | username | 3–15 of `A-Za-z0-9_` | `username` |
| | displayName | trimmed, 1–50 | `name` |
| | password | ≥ 8 characters, ≤ 72 bytes UTF-8 | `new-password` |

## Messages by status and field

| Form | Status | Field | Text |
|---|---|---|---|
| Sign-in | 401 | — | Email o contraseña incorrectos |
| Registration | 409 | `email` | Ese email ya está en uso |
| Registration | 409 | `username` | Ese usuario ya está en uso |
| Registration | 8 s limit, request sent | — | No sabemos si se creó tu cuenta. Probá iniciar sesión. |
| Both | 400 | a field of the form | the text of that field's own rule |
| Both | any other | — | `formatApiError` (last resort, with the request id) |
