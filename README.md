# x-challenge — Twitter clone MVP

Red social tipo Twitter para el challenge *AI Verified* de The Flock: registro y login, perfiles, tweets de hasta
280 caracteres, timeline cronológico con scroll infinito, follow, likes y búsqueda de usuarios, mobile-first.

> Estado: **scaffolding**. Las features se implementan con spec-kit (`specs/`) siguiendo `docs/orca-lanes.md`.

## Runbook

### Prerrequisitos

| Herramienta | Versión |
|---|---|
| Docker + Docker Compose | Docker 24+ con Compose v2 |
| Java (solo para desarrollo backend) | 21 |
| Node.js (solo para desarrollo frontend) | 22 |

### Levantar todo (un comando)

```bash
cp .env.example .env
docker compose up -d --build
```

- App: http://localhost:5173
- API: http://localhost:8080/api/v1 · Swagger UI (contrato): http://localhost:8080/swagger-ui.html
- Health: http://localhost:8080/actuator/health

### Seed

Con el stack levantado (o solo `db` y el backend corriendo):

```bash
./scripts/seed.sh
```

Carga 12 usuarios con 48 tweets, follows y likes cruzados. Solo necesita Docker, espera hasta 60 s a que el backend
cree las tablas y se puede repetir: no duplica ni modifica lo que ya existe.

| Email | Password | Qué se ve |
|---|---|---|
| `ana_dev@example.com` | `demo1234` | Timeline de más de una página, para probar el scroll infinito |

Los demás usuarios tienen la misma password; por ejemplo, `bruno_ux@example.com` o `carla_data@example.com`. Son
credenciales públicas de demo: no corras el seed en un entorno real.

### Modo desarrollo

```bash
docker compose up -d db                      # solo Postgres
cd backend && COOKIE_SECURE=false ./mvnw spring-boot:run   # API en :8080 (no lee .env; false para Safari)
cd frontend && npm ci && npm run dev         # SPA en :5173 (proxy /api → :8080)
```

### Tests

```bash
cd backend && ./mvnw verify      # unit + integración (Testcontainers, necesita Docker) + ArchUnit + cobertura ≥ 85 %
cd frontend && npm test          # Vitest + Testing Library + MSW
cd frontend && npm run e2e       # Playwright (con el stack levantado)
```

Reporte de cobertura del backend: `backend/target/site/jacoco/index.html`.

### Variables de entorno

| Variable | Descripción | Default dev |
|---|---|---|
| `DB_URL` / `DB_USER` / `DB_PASSWORD` | Conexión a PostgreSQL | `jdbc:postgresql://localhost:5432/xchallenge` |
| `JWT_SECRET` | Firma de los access tokens: se usa como string, la clave son sus bytes UTF-8 (≥ 32), no se decodifica de base64 | valor de desarrollo |
| `ACCESS_TOKEN_TTL` / `REFRESH_TOKEN_TTL` | Duración ISO-8601 | `PT15M` / `P7D` |
| `COOKIE_SECURE` | Atributo `Secure` de la cookie de refresh. En producción, `true` (ver abajo) | `false` en `.env.example` y compose; sin la variable, el backend usa `true` |
| `CORS_ALLOWED_ORIGINS` | Origen de la SPA | `http://localhost:5173` |
| `VITE_API_BASE_URL` (frontend) | Origen de la API si no es el mismo | vacío (proxy) |

### Autenticación: secreto, cookie y riesgos conocidos

**`JWT_SECRET` en producción.** El valor de `.env.example` es solo para desarrollo. Generá uno propio:

```bash
openssl rand -base64 48
```

El backend usa el string tal cual (sus bytes UTF-8 son la clave HMAC, no se decodifica de base64) y no arranca si
tiene menos de 32 bytes; el mensaje nombra la variable, nunca el valor.

**`COOKIE_SECURE`: `false` en local, `true` en producción.** La cookie de refresh es `HttpOnly; SameSite=Strict` y,
con `COOKIE_SECURE=true`, también `Secure`. El stack local corre en HTTP plano, donde Safari descarta las cookies
`Secure` (también en `http://localhost`) y cada recarga te manda a `/login`; lo mismo le pasa a cualquier navegador
si abrís la app por IP de la red local. Por eso `.env.example` y `docker-compose.yml` usan `false`. **En producción,
con HTTPS, tiene que ser `true`**: es lo que usa el backend si la variable no está definida. El E2E `webkit` cubre
este caso. Por IP de la red local el navegador tampoco tiene `navigator.locks`: los refresh se coordinan solo dentro
de cada pestaña y la consola avisa una vez.

**Riesgos conocidos, aceptados para el MVP** (`specs/001-auth/decisions.md`):

- **Sesión deslizante sin tope** (Q9): cada refresh da 7 días más desde ese momento; una sesión usada seguido no
  vence nunca. No hay tope absoluto desde el login.
- **Respuesta de refresh perdida → re-login** (Q14): si la respuesta del refresh se pierde en la red, el navegador
  vuelve a presentar el token viejo, el backend lo trata como reuso, revoca la sesión y el usuario tiene que
  volver a entrar.
- **Sin rate limit ni bloqueo por intentos fallidos** (Q11): nada frena una adivinación de passwords más allá del
  costo de BCrypt.
- **El 409 del registro revela si un email o username ya existe** (Q5, Q22): inevitable sin verificación de
  email. El login, en cambio, responde igual para email inexistente y password incorrecta.

## Arquitectura

```
React SPA (Vite, TanStack Query, Tailwind)
        │  REST /api/v1 · JSON · Problem Details · cursor pagination
        ▼
Spring Boot 3 — monolito modular
  auth · users · tweets · social · timeline · shared
        │  Spring Data JPA · Flyway
        ▼
PostgreSQL 16
```

- **Contract-first**: `contracts/openapi.yaml` es la fuente de verdad. El backend valida cada request/response de
  los tests de integración contra el contrato; el frontend genera sus tipos (`npm run gen:api`) y CI falla si
  están desactualizados.
- **Monolito modular** con reglas verificadas por ArchUnit (`ArchitectureTest`): cada módulo `api → application →
  domain ← infrastructure`, y los módulos se hablan solo por `application`.
- **Timeline fan-out on read** con paginación por cursor `(created_at, id)`: simple, consistente y suficiente a esta
  escala. Evolución: fan-out on write en Redis.
- **Auth propia**: JWT de 15 min + refresh token rotado en cookie httpOnly, guardado hasheado y revocable. Si un
  token ya rotado vuelve a aparecer (robo), se revoca toda la sesión. Detalle en `specs/001-auth/`.

Decisiones completas y alternativas descartadas: ver el RFC y `.specify/memory/constitution.md` (golden rules).

## Cómo se trabaja en este repo

- Golden rules: `.specify/memory/constitution.md`
- Flujo spec-driven: [GitHub Spec Kit](https://github.com/github/spec-kit) (`/speckit-*` en Claude Code)
- Multiagente con Orca: `docs/orca-lanes.md`
- Uso de IA: `AI_WORKFLOW.md`
