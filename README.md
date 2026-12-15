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

_Pendiente (lane 005)._ Un comando idempotente que carga 10+ usuarios con tweets, follows y likes cruzados.
Credenciales de un usuario de ejemplo: _pendiente_.

### Modo desarrollo

```bash
docker compose up -d db                      # solo Postgres
cd backend && ./mvnw spring-boot:run         # API en :8080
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
| `CORS_ALLOWED_ORIGINS` | Origen de la SPA | `http://localhost:5173` |
| `VITE_API_BASE_URL` (frontend) | Origen de la API si no es el mismo | vacío (proxy) |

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
- **Auth propia**: JWT de 15 min + refresh token rotado en cookie httpOnly, guardado hasheado y revocable.

Decisiones completas y alternativas descartadas: ver el RFC y `.specify/memory/constitution.md` (golden rules).

## Cómo se trabaja en este repo

- Golden rules: `.specify/memory/constitution.md`
- Flujo spec-driven: [GitHub Spec Kit](https://github.com/github/spec-kit) (`/speckit-*` en Claude Code)
- Multiagente con Orca: `docs/orca-lanes.md`
- Uso de IA: `AI_WORKFLOW.md`
