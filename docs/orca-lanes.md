# Desarrollo multiagente con Orca

Orca corre un agente por **git worktree**. Este documento define qué se paraleliza, quién es dueño de qué y en qué
orden se mergea, para que los agentes no se pisen y el historial de `main` cuente una progresión lógica
(lo evalúan: 15 % del puntaje).

## Regla de oro del paralelismo

**Las decisiones se toman en serie; la implementación va en paralelo.** El grill, las specs y los planes los
revisás vos, uno por uno, sobre `main`. Recién con las specs aprobadas se abren worktrees y cada agente implementa
su feature.

## Fases

```
Fase 0  scaffolding (hecho)                                  main
Fase 1  specs de todas las features, en serie                main   ← vos + 1 agente
Fase 2  001-auth (+ entidad User mínima)  ║  frontend-shell con MSW
Fase 3  002-profile-search ║ 003-tweets ║ 004-social ║ frontend-features
Fase 4  005-timeline + seed  ║  006-e2e-auth
Fase 5  docs, Runbook desde clon limpio, bonus
```

1. **Specs en serie, sobre `main`.** Para cada feature: `/grill-me` → `/speckit-specify` → `/speckit-clarify` →
   `/speckit-plan` → `/speckit-tasks` → `/speckit-analyze`. Se commitean en `main` (`docs(specs): …`). Hacerlo en
   serie evita que dos worktrees creen el mismo número de spec (`specs/00N-…`).
2. **Auth primero.** Todo lo demás necesita usuario autenticado. Una sola lane, revisada línea por línea
   (tokens, passwords).
3. **El frontend arranca en paralelo con auth**: el contrato ya está completo, así que trabaja contra MSW con los
   tipos generados. Cuando el backend está, solo cambia la URL.
4. **Fase 3 en paralelo** (3 o 4 worktrees). **Fase 4** necesita tweets y social mergeados.

## Lanes y dueños

| Lane (rama/worktree) | Dueña de | No toca (pide cambio) |
|---|---|---|
| `001-auth` | `auth/**`, `SecurityConfig`, `users/domain/User` + `UserRepository` | — |
| `002-profile-search` | `users/**` (salvo lo creado por auth) | `SecurityConfig` |
| `003-tweets` | `tweets/**` | `users/**` |
| `004-social` | `social/**` (follows, likes) | `users/**`, `tweets/**` |
| `005-timeline` | `timeline/**`, seed | resto |
| `frontend-*` | `frontend/src/**` de su pantalla, `src/test/handlers/<feature>.ts` | `src/api/schema.d.ts` (se genera) |
| `006-e2e-auth` | `frontend/e2e/**` | — |

Archivos compartidos y cómo se cambian:

- **`contracts/openapi.yaml`**: ya cubre todo el MVP. Si una lane necesita cambiarlo, lo hace en un commit aparte
  `feat(api): …`, se mergea primero a `main` y las demás lanes rebasean.
- **Migraciones**: el esquema inicial ya está. Una migración nueva lleva versión con timestamp
  (`V2026_12_15_1030__…`) para que dos worktrees nunca choquen.
- **Pantallas del front sobre `frontend-shell`** (interfaces en
  `specs/007-frontend-shell/contracts/ui-session.md`):
  - la sesión se lee y se cambia solo con `useAuth()` (`user`, `login`, `register`, `logout`). Nadie abre una sesión
    por su cuenta: login y registro corren dentro del lock de sesión;
  - cada lane reemplaza su `Placeholder` en `App.tsx` y llama a `useDocumentTitle`. Las rutas son públicas salvo que
    estén dentro de `ProtectedRoute`;
  - las query keys no llevan el id del usuario: al cambiar de usuario se vacía el caché y las páginas se montan de nuevo,
    así que su estado local se pierde;
  - para volver a una página después de entrar se usa `loginPath(location)`. Nunca se navega a un `next` crudo:
    `GuestOnlyRoute` ya lo valida con `afterSignIn` (open redirect, Q17 de 001-auth).
- **Contador de 280 en las pantallas** (`frontend-*`): el backend cuenta puntos de código Unicode, no unidades UTF-16, y
  recorta los espacios de las puntas antes de contar (003-tweets, D4 y D5). En el front se cuenta con
  `[...texto.trim()].length`, nunca con `texto.length`, que cuenta un emoji simple como 2. Tampoco sirve `maxLength` en
  el `<textarea>`, porque cuenta igual que `.length`. El test del compositor incluye un tweet de 280 emojis.
- **Buscar un usuario por username**: `UserAccountService.findAccountByUsername` (módulo `users`), que no distingue
  mayúsculas. Vacío → 404. Ninguna lane agrega su propia búsqueda.
- **Lecturas entre módulos**: un módulo puede **leer** tablas de otro con SQL, desde su propia `infrastructure`
  (contadores del perfil, `likeCount`, `likedByMe`, `followedByMe`, si un tweet existe). Así no hay ciclos como
  `users ↔ social` ni consultas N+1. Reglas:
  - solo `SELECT`: **cada tabla la escribe su módulo dueño**. Lo verifica `TableOwnershipTest`, y una tabla nueva
    suma su dueño ahí, en el commit de su migración;
  - no se importan clases de otro módulo ni se mapean sus tablas con entidades;
  - quien lee respeta los filtros del dueño: un tweet borrado es `deleted_at IS NOT NULL` y no se cuenta ni se muestra.

  | Tabla | Dueño |
  |---|---|
  | `refresh_tokens` | `auth` |
  | `users` | `users` |
  | `tweets` | `tweets` |
  | `follows`, `likes` | `social` |

## Cómo correrlo en Orca

1. Abrí el repo en Orca. En `main`, una pestaña con Claude Code para la Fase 1 (specs).
2. Para cada lane: **New worktree** con el nombre de la rama (`003-tweets`), agente Claude Code, prompt inicial:
   > Implementá `specs/003-tweets` con `/speckit-implement`. Respetá la constitución y `docs/orca-lanes.md`
   > (tu lane es 003-tweets). Test primero, commits chicos. Al terminar corré `./mvnw verify` y resumí qué
   > cambiaste fuera de tu lane.
3. Dejá **un worktree revisor** (otro agente, contexto limpio) que corre `/speckit-analyze` y revisa el diff de cada
   lane antes del merge: que no juzgue su propio trabajo el mismo agente que lo escribió.
4. Revisás el diff en Orca, dejás comentarios en las líneas y se los devolvés al agente.
5. Merge: CI verde → `git rebase main` en la rama de la lane → `git merge --no-ff` a `main`. Nunca squash.
6. Anotá en `AI_WORKFLOW.md` qué propuso cada agente y qué cambiaste.

## Cuántos agentes

Con 72 h y un solo revisor humano, **3 agentes implementando + 1 revisor** es el techo útil. Más que eso y el
cuello de botella pasa a ser tu revisión, que es justo lo que evalúan.
