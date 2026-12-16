# Interfaces — 007-frontend-shell

`contracts/openapi.yaml` does not change. These are the interfaces other frontend lanes build on.

## Routes

| Path | Access | Without a session | Title |
|---|---|---|---|
| `/` | session | `/login?next=%2F` | Inicio |
| `/search` | public | same page | Buscar |
| `/u/:username` | public | same page | @username |
| `/login` | guests | — | Iniciar sesión |
| `/register` | guests | — | Crear cuenta |
| anything else | public | same page | Página no encontrada |

Signed-in users on a guest route go to `afterSignIn(next)` with `replace`. Titles are `<title> · x-challenge`.

## `useAuth()`

```ts
interface AuthContextValue {
  status: 'loading' | 'authenticated' | 'anonymous' | 'error'
  user: UserSummary | null
  error: unknown
  endedBy: 'logout' | 'logout-elsewhere' | 'expired' | null
  logoutFailed: boolean
  retry(): void
  login(credentials: LoginRequest): Promise<void>   // rejects with ApiError or TypeError
  register(data: RegisterRequest): Promise<void>     // same
  logout(): Promise<void>                            // never rejects; a failure sets logoutFailed
}
```

`logout` changes: in 001-auth it rejects when the server call fails.

## For `frontend-features`

- Replace the placeholder elements in `App.tsx`; keep the route table.
- Call `useDocumentTitle(title)` in each page.
- No user id in query keys: the cache is cleared when the user changes.
- Pages remount when the user changes, so local state does not survive it.
