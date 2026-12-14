# CLAUDE.md — agent guide for x-challenge

Read first: `.specify/memory/constitution.md` (golden rules, non-negotiable) and `contracts/openapi.yaml` (API contract).

## Project
Twitter clone MVP — Spring Boot 3 / Java 21 / PostgreSQL 16 / React + Vite + TS. Monorepo:

```
backend/     Spring Boot modular monolith (com.xchallenge.{auth,users,tweets,social,timeline,shared})
frontend/    React SPA (Vite, TanStack Query, Tailwind, Vitest, MSW, Playwright)
contracts/   openapi.yaml — source of truth for the API
specs/       spec-kit features (spec.md, plan.md, tasks.md per feature)
docs/        architecture notes, ADRs, Orca lanes
```

## Commands
| What | Command |
|---|---|
| DB only | `docker compose up -d db` |
| Backend tests + coverage + arch rules | `cd backend && ./mvnw verify` |
| Backend run | `cd backend && ./mvnw spring-boot:run` |
| Frontend dev | `cd frontend && npm run dev` |
| Regenerate API types | `cd frontend && npm run gen:api` |
| Frontend tests | `cd frontend && npm test` |
| E2E | `cd frontend && npm run e2e` |

## Rules for agents
- Work through spec-kit: `/speckit-specify` → `/speckit-clarify` → `/speckit-plan` → `/speckit-tasks` → `/speckit-analyze` → `/speckit-implement`. Use `/grill-me` before specifying anything non-trivial.
- Contract first: edit `contracts/openapi.yaml` before code. Never hand-write API types in the frontend.
- Write the failing test before the implementation. Never disable, skip or weaken a test to get green; never lower the JaCoCo threshold.
- Stay inside your lane (see `docs/orca-lanes.md`). Files owned by another lane (`SecurityConfig`, `GlobalExceptionHandler`, shared pagination, `openapi.yaml` sections) are changed only in small, separate commits, and you say so in your summary.
- Migrations: new file only, timestamp version (`V2026_12_14_1700__desc.sql`), never edit a merged one.
- Small Conventional Commits that build. Never squash, never force-push `main`, never commit secrets.
- Stop and ask the engineer before touching auth/token code, authorization checks or the data model; those are reviewed line by line.
- After each feature, add an entry to `AI_WORKFLOW.md`.
