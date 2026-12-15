# Contract changes — 001-auth

`contracts/openapi.yaml` stays the single source of truth (constitution I). These are the edits this feature
makes to it, **before any code**, in two `feat(api)` commits. After each one: `npm run gen:api`, commit the
regenerated `schema.d.ts` with it, and `./mvnw verify` stays green (no endpoint is implemented yet, so only
`SmokeIT`/`RequestIdIT` exercise the contract).

Commit A carries the decisions that change shapes and statuses (Q2, Q3, Q19, Q22) and lands on `main` together
with the specs, so the frontend lanes generate types from it. Commit B is descriptions and headers only and goes
in the implementation worktree (engineer's call, 2026-12-14).

## Commit A — `feat(api): auth semantics from the 001-auth grill (Q2, Q3, Q19, Q22)` (T001)

1. **`POST /auth/logout`** (Q2)
   - `security: [{refreshCookie: []}]` (was the global `bearerAuth`).
   - Description: "Idempotent. Revokes the session of the refresh cookie, if any, and clears the cookie.
     Always 204."
   - Responses: `204` with `X-Request-Id` and `Set-Cookie: RefreshCookieCleared`; **remove `401`**.
   - New **`components/headers/RefreshCookieCleared`**: `refresh_token=; Max-Age=0; Path=/api/v1/auth; …`.
2. **Optional bearer on public reads** (Q3): `searchUsers`, `getUser`, `getUserTweets`, `getFollowers`,
   `getFollowing`, `getTweet`:
   - `security: [{}, {bearerAuth: []}]` (anonymous or bearer).
   - Add `'401': { $ref: '#/components/responses/Unauthorized' }` with description "Bearer present but invalid
     or expired".
   - Description line: "`followedByMe`/`likedByMe` reflect the bearer's user; `false` for anonymous viewers."
3. **`AuthResponse.user`** → `$ref: '#/components/schemas/UserSummary'` (Q19).
4. **`/auth/register` `409`**: own response with description "Email and/or username already taken; `errors`
   lists each clashing field (`email`, `username`) with message `already taken`" and an example with both
   (Q22). `Problem.errors` already exists.

## Commit B — `feat(api): auth cookie attributes and descriptions` (T002)

1. **`components/headers/RefreshCookie`** (Q10): description
   `refresh_token=<opaque>; HttpOnly; Secure; SameSite=Strict; Path=/api/v1/auth; Max-Age=<REFRESH_TOKEN_TTL in s>`
   and a note that `Secure` can be disabled with `COOKIE_SECURE=false` for plain-HTTP local/LAN access.
2. `/auth/refresh` `401` description: "Missing, unknown, expired or revoked refresh token. Reuse of a rotated
   token also revokes its whole session family."
3. `/auth/register`, `/auth/login`, `/auth/refresh`, `/auth/logout`: note "The server ignores any
   `Authorization` header on `/auth/**`" (research.md R6).
4. **`/auth/login` `401`** description: "Invalid email or password. Same body for unknown email and wrong
   password" (Q5).
5. `RegisterRequest.password` description: "8–72 characters and at most 72 bytes in UTF-8" (Q6).
   `RegisterRequest.displayName`: "Trimmed; must not be blank" (Q7). `email`: "Case-insensitive; stored
   trimmed and lowercased" (Q7).

## Frontend impact

- `schema.d.ts` regenerated in both commits; `check:api` in CI enforces it.
- MSW handlers (`src/test/handlers.ts`) for `/auth/*` follow the new shapes (`UserSummary`, logout 204 only).

## Contract tests that pin these changes

| Change | Test |
|---|---|
| logout 204 without bearer, with and without cookie, twice | `AuthLogoutIT` |
| public read with valid / no / expired bearer | `OptionalAuthIT` (against `getTweet`/`getUser` stubs or 404 path) |
| register 409 lists both fields | `AuthRegisterIT` |
| `AuthResponse.user` is a `UserSummary` | contract validator on every auth IT |
