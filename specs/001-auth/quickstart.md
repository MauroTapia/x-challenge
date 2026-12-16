# Quickstart — validate 001-auth

How to prove the feature works end to end. Contract details: [contracts/openapi-changes.md](./contracts/openapi-changes.md);
data: [data-model.md](./data-model.md).

## Prerequisites

```bash
cp .env.example .env            # dev secret is long enough; COOKIE_SECURE=false for local HTTP
docker compose up -d --build    # db + backend + frontend
```

The local stack is plain HTTP, so `.env.example` sets `COOKIE_SECURE=false`: Safari drops `Secure` cookies there
(Q10, corrected). To see that failure, set it to `true` and restart the backend.

## Automated checks (Definition of Done)

```bash
cd backend && ./mvnw verify          # ITs below + ArchUnit + Spotless + coverage ≥ 85 %
cd ../frontend && npm test && npm run lint && npm run format:check && npm run check:api
```

Expected green, among others: `AuthRegisterIT`, `AuthRegisterRaceIT`, `AuthLoginIT`, `AuthRefreshIT`,
`AuthRefreshReuseIT` (four outcomes + concurrent rotation), `AuthLogoutIT`, `OptionalAuthIT`, `AuthLoggingIT`
(XI.5), `GlobalExceptionHandlerTest` (401 and 409 with `errors[]`), `ArchitectureTest` (no Spring Security outside
`auth`); front: `client.test.ts` (request id, bearer), `refreshCoordinator.test.ts` (single refresh, replay
once), `twoTabs.test.ts` (no reuse), `withAuthLock.test.ts`, `broadcast.test.ts` (SC-008), `logout.test.ts`,
`safeNext.test.ts`, `formatApiError.test.ts`, `AuthProvider.test.tsx`.

## Manual run (curl, backend on :8080)

```bash
API=http://localhost:8080/api/v1; JAR=$(mktemp)

# 1. Register → 201, Location, Set-Cookie, user is a UserSummary
curl -si -c $JAR -H 'Content-Type: application/json' \
  -d '{"email":"Ada@Example.com ","password":"correct horse","username":"Ada_L","displayName":"Ada"}' \
  $API/auth/register

# 2. Same email in another case → 409 with errors[{field:"email"}]
curl -s -H 'Content-Type: application/json' \
  -d '{"email":"ada@example.com","password":"correct horse","username":"other","displayName":"X"}' \
  $API/auth/register

# 3. Login, wrong password vs unknown email → identical 401 bodies (except requestId)
# 4. Refresh → 200, cookie rotated; replay the OLD cookie → 401 and the new one stops working (reuse)
# 5. Logout twice → 204 both times, Set-Cookie Max-Age=0
# 6. Public read with an expired/invalid bearer → 401; without bearer → 200 anonymous
```

## Manual run (browser)

1. Sign up at `/register` (form from `frontend-shell`, or call the API and reload): you land signed in.
2. Reload: a loader appears briefly, then the page; no trip to `/login`.
3. Open two tabs; wait > 15 min (or set `ACCESS_TOKEN_TTL=PT30S`): both keep working; backend log shows no
   `refresh token reuse detected`.
4. Sign out in one tab: the other switches to `/login` immediately, without reloading.
5. Visit `/login?next=//evil.example`, sign in: you land on `/`.
6. Backend logs (even with `LOGGING_LEVEL_COM_XCHALLENGE=DEBUG`): no password, email, token or cookie values.
