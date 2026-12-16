# Implementation Plan: Frontend shell — sign-in, registration and navigation

**Branch**: `007-frontend-shell` (implementation; plan written on `docs/frontend-shell-spec`) | **Date**: 2026-12-16 |
**Spec**: [spec.md](./spec.md) | **Decisions**: [decisions.md](./decisions.md)

## Summary

Sign-in and registration forms, a responsive layout with navigation and user menu, and a not-found page, on top of the
001-auth session layer. That layer is extended first: sign-in and registration inside the cross-tab lock, the reason a
session ended, data discarded between users, an 8-second limit on every session call, and a sign-out that is immediate here and
retried on the server. No API or database change. Technical choices: [research.md](./research.md) (R1–R10).

## Technical Context

**Language/Version**: TypeScript 5.9

**Primary Dependencies**: React 19, React Router 7, TanStack Query 5, openapi-fetch 0.17, Tailwind 4. No new ones (Q6)

**Storage**: none; session state in memory only

**Testing**: Vitest, Testing Library (`getByLabelText`), MSW; existing Playwright specs on Chromium, mobile and WebKit

**Target Platform**: evergreen browsers including Safari

**Project Type**: web application; `frontend/` only, plus one nginx directive

**Performance Goals**: a way forward within 10 s with the server unreachable (SC-003)

**Constraints**: usable from 320 px; keyboard only; Spanish UI; nothing but the generated types for API shapes

**Scale/Scope**: 2 forms, 6 fields, 6 routes

## Constitution Check

*GATE: checked before Phase 0 and again after Phase 1 design. Result: PASS, no violations.
The first version broke XIII.4 (an expired session stayed on public pages); `/speckit-analyze` caught it and Q24 changed.*

| Rule | How the plan complies |
|---|---|
| I Contract-first | No contract change; forms use the generated `LoginRequest` and `RegisterRequest` |
| II Tests ship | Each acceptance scenario maps to a test, red first; the phone layout in Playwright at 320 px, since jsdom computes no layout; the two required frontend tests this lane owns are sign-in and registration. Full E2E: `006-e2e-auth` (Q10) |
| III, V–VIII, X.1–X.6 | N/A: no backend code |
| IV Security | Everything under `src/api/session`, `src/api/client.ts` and `AuthProvider` is marked 🔍 and reviewed line by line; tokens stay in memory; `safeNext` at redirect time |
| IX YAGNI | No form library, dark mode, recovery or "remember me" |
| X.7 Data access | Screens call `useAuth()`, never `fetch`. Session calls live in `src/api/session`, as in 001-auth |
| XI.5 No secrets | Passwords live only in form state and are never logged |
| XI.7 Request id | Unexpected errors go through `formatApiError`, which shows it |
| XIII.1–3 Retry | Sign-in and registration never retried; sign-out at most twice, same predicate and backoff |
| XIII.4 Refresh | Single refresh and single replay kept; the replay now also requires the same user (R2). A rejected refresh leads to `/login` from every page, public ones included (Q24) |
| XIII.5 | Tests keep `retry: false`; sign-out retries use an injected delay |
| XIV Formatting | Prettier; no mixed `style:` commits |

**Lane check** (docs/orca-lanes.md): the lane owns its screens in `frontend/src`. It also changes code written by
001-auth (`src/api/session`, `src/api/client.ts`, `src/auth`), `frontend/nginx.conf`, `frontend/e2e` and
`docs/orca-lanes.md`. Each goes in
its own commit and is named in the PR.

## Project Structure

### Documentation (this feature)

```text
specs/007-frontend-shell/
├── decisions.md  spec.md  plan.md  research.md  data-model.md  quickstart.md
├── contracts/ui-session.md
├── checklists/requirements.md
└── tasks.md             # /speckit-tasks
```

### Source Code (repository root)

```text
frontend/
├── e2e/layout.spec.ts                       # 320 px, Chromium and WebKit (lane 006)
├── nginx.conf                               # proxy_connect_timeout (R10)
└── src/
    ├── api/
    │   ├── client.ts                        # 🔍 replay only for the same user (R2)
    │   └── session/
    │       ├── withAuthLock.ts              # 🔍 optional signal (R5)
    │       ├── refreshCoordinator.ts        # 🔍 login, register, reason, timeout (R1, R3, R5)
    │       ├── authTimeout.ts               # 🔍 8 s signal and AuthTimeoutError (R5)
    │       ├── logout.ts                    # 🔍 local first, retries in one lock section (R6)
    │       └── afterSignIn.ts               # safeNext + no auth page (R8)
    ├── auth/
    │   ├── AuthProvider.tsx, authContext.ts # 🔍 endedBy, logoutFailed, cache and remount (R3, R4, R6)
    │   ├── SessionGate.tsx, ProtectedRoute.tsx, GuestOnlyRoute.tsx
    │   ├── SessionNotice.tsx                # expired / sign-out failed
    │   ├── validation.ts, authErrors.ts
    ├── components/
    │   ├── form/{useForm.ts, TextField.tsx, PasswordField.tsx}
    │   ├── Layout.tsx, Navigation.tsx, UserMenu.tsx
    │   └── useDocumentTitle.ts
    ├── pages/{LoginPage, RegisterPage, NotFoundPage, Placeholder}.tsx
    ├── test/authServer.ts                   # + login, register, logout
    └── App.tsx
```

Tests sit next to each file.

**Structure Decision**: existing `frontend/` SPA; only `components/form/` is new.

## Delivery order (for /speckit-tasks)

1. Session layer, all 🔍: lock signal → coordinator → interceptor guard → sign-out → `AuthProvider`.
2. Routing (`SessionGate`, guards) and form components.
3. US1 registration → US2 sign-in → US3 layout, menu and sign-out → US4 public pages → US5 notices.
4. nginx, docs, manual run.

## Complexity Tracking

No constitution violations to justify.

Technical consequences the engineer accepted after the first analysis:
- **R2 / H1**: latent security bug of 001-auth, fixed in T006.
- **R4**: pages remount when the user changes, so their local state is lost.
- **R5**: a call cut at 8 s may have been processed: a renewal can end in signing in again, a registration may have
  created the account.
- **R10**: the proxy limit is checked by hand only.
- `useAuth().logout` stops rejecting; a failure is state instead.
