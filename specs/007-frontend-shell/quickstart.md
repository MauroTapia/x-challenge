# Quickstart — validate 007-frontend-shell

Routes and session API: [contracts/ui-session.md](./contracts/ui-session.md). States and messages:
[data-model.md](./data-model.md).

## Automated

```bash
cd frontend && npm test && npm run lint && npm run format:check && npm run typecheck && npm run check:api && npm run build
cp ../.env.example ../.env && docker compose -f ../docker-compose.yml up -d --build
BASE_URL=http://localhost:5173 npm run e2e       # desktop, mobile and webkit
```

If other containers hold 5432, 8080 or 5173, use a compose override with other host ports.

## By hand, against the real stack (http://localhost:5173)

1. `/` without a session → loader, then `/login?next=%2F`, with no "session expired" message.
2. Follow "Crear cuenta", register → land on "Inicio"; the user menu shows you.
3. Sign out → `/login`, no `next`. Register again with the same email and username → both fields in error.
4. Sign in with a wrong password → message, email kept, password empty and focused. Then with the right one; reload →
   still signed in; "back" does not show the form.
5. `/login?next=//evil.example`, sign in → land on `/`.
6. Two tabs, one on `/` and one on `/u/<you>`: sign out in a third → the first goes to `/login`, the second stays as a
   visitor.
7. `docker compose stop backend`, open `/` → "Reintentar" in about 3 s. `docker compose start backend`, retry → works.
8. Open `/register`, `docker compose pause backend`, register → at 8 s, "No sabemos si se creó tu cuenta". Open `/` →
   "Reintentar" at 8 s. `unpause`. Repeat with `npm run dev` (Vite proxy).
9. Signed in, `stop backend`, sign out → `/login` at once, then the notice. `start backend`, "Reintentar" → it goes away.
10. With `ACCESS_TOKEN_TTL=PT30S`, sign in, delete the `refresh_token` cookie, wait 60 s and
    make a request → `/login?next=…` with "Tu sesión venció", from a public page too. (Placeholders make no requests yet: covered by tests until
    `frontend-features`.)
11. 320 px wide: bottom bar, top user menu, no horizontal scrolling. Complete both forms with the keyboard only.

## Safari (engineer)

Sign in, reload, and confirm the session is still there (Q10, 001-Q10). Then steps 3, 6 and 8.
