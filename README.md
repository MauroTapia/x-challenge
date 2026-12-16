# x-challenge — Twitter clone MVP

Red social tipo Twitter para el challenge *AI Verified* de The Flock: registro y login, perfiles, tweets de hasta
280 caracteres, timeline cronológico con scroll infinito, follow, likes y búsqueda de usuarios, mobile-first.

## Estado

| Parte | Estado |
|---|---|
| API completa: auth, perfil, búsqueda, tweets, follow, likes y timeline | Terminada |
| Frontend: registro, login, logout, sesión, rutas protegidas y layout responsive | Terminado |
| Frontend: pantallas Inicio, Buscar y Perfil | Terminadas |
| Seed con datos de demo | Terminado |

## Runbook

### Prerrequisitos

| Herramienta | Versión | Para qué |
|---|---|---|
| Docker con Compose v2 | Docker 24 o posterior | Es lo único que hace falta para levantar la app y correr el seed |
| Java (JDK) | 21 | Desarrollo y tests del backend. Maven no hace falta: lo baja `./mvnw` |
| Node.js | 22 | Desarrollo y tests del frontend |

Los puertos **5173**, **8080** y **5432** tienen que estar libres. La primera vez hace falta conexión a internet.

### Levantar todo

```bash
cp .env.example .env && docker compose up -d --build
```

- App: http://localhost:5173
- API: http://localhost:8080/api/v1
- Swagger UI, con el contrato: http://localhost:8080/swagger-ui.html
- Health: http://localhost:8080/actuator/health. Cuando responde `{"status":"UP"}`, la API está lista.

La primera vez tarda varios minutos, porque descarga las dependencias. Si el build falla al descargar Maven
(`Failed to fetch … apache-maven`), es la red: repetí el comando.

```bash
docker compose logs -f backend   # ver los logs
docker compose down              # frenar; los datos se conservan
docker compose down -v           # frenar y borrar la base
```

### Datos de demo

Con el stack levantado:

```bash
./scripts/seed.sh
```

Carga 12 usuarios con 48 tweets, y follows y likes cruzados. Solo necesita Docker, espera hasta 60 s a que el backend
cree las tablas y se puede repetir: no duplica ni modifica lo que ya existe.

| Email | Password | Qué tiene |
|---|---|---|
| `ana_dev@example.com` | `demo1234` | Un timeline de más de una página, para probar el scroll infinito |

Todos los usuarios de demo usan la misma password; por ejemplo, `bruno_ux@example.com` o `carla_data@example.com`. Son
credenciales públicas: no corras el seed en un entorno real.

### Modo desarrollo

Cada bloque va en su terminal, desde la raíz del repo. Si el stack completo está levantado, frenalo antes: usa los
mismos puertos.

```bash
docker compose up -d db                                     # 1. solo PostgreSQL
```

```bash
cd backend && COOKIE_SECURE=false ./mvnw spring-boot:run    # 2. API en :8080
```

```bash
cd frontend && npm ci && npm run dev                        # 3. SPA en :5173, con proxy de /api a :8080
```

El backend no lee `.env`: usa los valores por defecto de `application.yml` o las variables exportadas en la terminal. El
seed funciona igual en este modo.

### Tests

| Qué | Comando | Necesita |
|---|---|---|
| Backend completo: unitarios, integración, arquitectura, formato y cobertura | `cd backend && ./mvnw verify` | Docker (Testcontainers) |
| Un solo test del backend | `cd backend && ./mvnw test -Dtest=DeleteTweetIT` | Docker, si termina en `IT` |
| Frontend: unitarios y de integración, con MSW | `cd frontend && npm ci && npm test` | — |
| Frontend: contrato, lint, formato y tipos | `cd frontend && npm run check:api && npm run lint && npm run format:check && npm run typecheck` | — |
| E2E en Chromium, mobile y WebKit | `cd frontend && npx playwright install chromium webkit && npm run e2e` | El stack levantado |

`./mvnw verify` falla si la cobertura de líneas baja de 85 %; hoy es de 98 %. El reporte queda en
`backend/target/site/jacoco/index.html`. El CI corre todo esto en cada PR y en cada push a `main`.

### Variables de entorno

Todas tienen un valor por defecto para desarrollo; `.env.example` es el punto de partida.

| Variable | Descripción | Valor en desarrollo | ¿La usa el compose? |
|---|---|---|---|
| `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | Base y credenciales que crea el contenedor de PostgreSQL | `xchallenge` las tres | Sí |
| `JWT_SECRET` | Clave que firma los access tokens: al menos 32 bytes, tomados tal cual, sin decodificar base64 | Un valor de desarrollo | Sí |
| `COOKIE_SECURE` | Atributo `Secure` de la cookie de refresh. **`true` en producción** | `false` en `.env.example`; sin la variable, el compose usa `false` y el backend, `true` | Sí |
| `CORS_ALLOWED_ORIGINS` | Origen de la SPA | `http://localhost:5173` | Sí |
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | Conexión del backend a PostgreSQL | `jdbc:postgresql://localhost:5432/xchallenge`, `xchallenge`, `xchallenge` | No: las arma con las `POSTGRES_*` |
| `ACCESS_TOKEN_TTL`, `REFRESH_TOKEN_TTL` | Duración de cada token, en ISO-8601 | `PT15M` y `P7D` | No: solo al correr el backend por fuera |
| `PORT` | Puerto del backend | `8080` | No |
| `VITE_API_BASE_URL` | Origen de la API, si no es el mismo que el de la SPA. Se lee al compilar el frontend | Vacío | No |
| `VITE_API_PROXY_TARGET` | Destino del proxy de `npm run dev` | `http://localhost:8080` | No |

**Antes de producción:**

- **`JWT_SECRET`:** generá uno propio con `openssl rand -base64 48`. El backend no arranca si tiene menos de 32 bytes.
- **`COOKIE_SECURE=true`**, con HTTPS. En local va `false` porque el stack usa HTTP, donde Safari descarta las cookies
  `Secure`: cada recarga cerraría la sesión. Lo mismo pasa en cualquier navegador si abrís la app por la IP de la red
  local.

## Arquitectura

```
React SPA (Vite, TanStack Query, Tailwind)
        │  REST /api/v1 · JSON · Problem Details · paginación por cursor
        ▼
Spring Boot 3 — monolito modular
  auth · users · tweets · social · timeline · shared
        │  Spring Data JPA · Flyway
        ▼
PostgreSQL 16
```

- **Módulos:** cada uno tiene las capas `api → application → domain ← infrastructure`. ArchUnit verifica las reglas en
  cada build.
- **Contrato primero:** `contracts/openapi.yaml` es la fuente de verdad. Los tests de integración validan requests y
  responses contra el contrato, y los tipos del frontend se generan desde ahí. El CI falla si quedan desactualizados.
- **Datos:** cinco tablas (`users`, `tweets`, `follows`, `likes`, `refresh_tokens`), con migraciones de Flyway que no se
  editan después de mergeadas.

### Por qué este stack

- **Java 21 y Spring Boot 3:** es el stack del puesto y donde trabajo más rápido y con más seguridad.
- **PostgreSQL 16:** follows y likes son relaciones; las claves compuestas y los índices resuelven la unicidad y el orden.
- **React, Vite y TypeScript, con TanStack Query y Tailwind:** TanStack Query resuelve el caché y el scroll infinito.

### Decisiones y alternativas

| Tema | Decisión | Alternativa descartada y por qué |
|---|---|---|
| Arquitectura | Monolito modular | Microservicios: más piezas sin beneficio a esta escala. Next.js con API routes: muestra menos del backend en Java |
| Timeline | Se arma al leer (fan-out on read), en una sola query | Precalcularlo al escribir en Redis: lecturas más rápidas, pero escrituras caras y otra pieza. Es la evolución natural |
| Paginación | Cursor opaco con `(created_at, id)` | `OFFSET`: duplica o saltea elementos cuando entran tweets nuevos |
| Sesión | JWT de 15 minutos en memoria y refresh token en cookie `HttpOnly`, guardado hasheado y rotado en cada uso | Access token en `localStorage`: queda expuesto a XSS |
| Robo de refresh token | Si reaparece un token ya rotado, se revoca toda la sesión | Responder solo 401: el token robado seguiría sirviendo |
| Varias pestañas | Un lock del navegador (`navigator.locks`) deja que una sola pestaña renueve la sesión a la vez | Período de gracia en el servidor: obliga a guardar el token nuevo cifrado |
| Like y follow | Idempotentes: clave compuesta y `ON CONFLICT DO NOTHING` | Responder error al repetir: un reintento del cliente fallaría |
| Borrado de tweets | Lógico (`deleted_at`). Uno ajeno da 403; uno ajeno ya borrado, 404 | 403 siempre: revelaría que el tweet existió |
| 280 caracteres | Se cuentan puntos de código Unicode, igual que el contrato y PostgreSQL | `@Size`: cuenta cada emoji como 2 |
| Contadores | Se calculan con queries | Columnas desnormalizadas: más rápidas, pero hay que mantenerlas consistentes |
| Datos entre módulos | Un módulo puede leer tablas de otro con SQL, pero solo el dueño las escribe | Pasar todo por servicios: ciclos entre módulos y consultas N+1 |
| Búsqueda | Coincidencia parcial por nombre o username, con la cuenta más nueva primero | Orden por relevancia: necesita otro cursor y más SQL |
| Seed | Script SQL fuera de la aplicación | Código Java: agrega datos de demo al jar de producción. Un script contra la API: no es idempotente y todos los tweets tendrían la misma hora |

El detalle está en `docs/rfc.md`, en el `decisions.md` de cada carpeta de `specs/` y en
`.specify/memory/constitution.md`.

## Pendientes y riesgos conocidos

### Pendientes

- **Registro con un carácter nulo en el nombre:** responde 500 en vez de 400. El formulario no lo genera en un uso normal.
- **Registro con un nombre de muchos emojis:** 50 emojis dan 400, aunque el contrato los permite, porque `@Size` cuenta
  cada uno como 2. Los dos errores están en `RegisterRequest`; la solución ya existe en `UpdateProfileRequest`.
- **E2E del flujo de auth completo y de las pantallas:** hoy los E2E cubren la redirección a login sin sesión, que la sesión sobreviva a una
  recarga y el layout. Falta uno que recorra registro, login, ruta protegida y logout con los formularios, y otro de
  tweets, follow y búsqueda. Todo eso está probado con Vitest y MSW.
- **Un request por fila en las listas de usuarios:** la API no dice en las listas si ya seguís a cada uno, así que con
  sesión abierta cada fila pide ese perfil (hasta 20 por página). Se resuelve sumando `followedByMe` al contrato.
- **Safari:** los E2E corren en WebKit, el motor de Safari. Falta la prueba a mano en Safari.

### Riesgos aceptados para el MVP

- **Un logout se puede perder:** si cerrás la pestaña apenas hacés clic en "Cerrar sesión", el pedido puede no llegar al
  servidor y la sesión sigue abierta en ese navegador. Importa en una computadora compartida. Pasó en Chromium y no en
  WebKit. La alternativa es mostrar "Cerrando sesión…" hasta que el pedido salga (`specs/007-frontend-shell`, Q16).
- **Sin rate limiting ni bloqueo por intentos fallidos:** contra la adivinación de passwords solo está el costo de
  BCrypt, y nada limita cuántos tweets o follows crea una cuenta.
- **Sesión sin vencimiento absoluto:** cada renovación suma 7 días, así que una sesión que se usa seguido no vence nunca.
- **Respuesta de renovación perdida:** si la red se corta justo al renovar la sesión, hay que volver a entrar.
- **El registro revela si un email o un username ya existe:** es inevitable sin verificación de email. El login responde
  igual en los dos casos.

### Fuera de alcance

Mensajes directos, retweets, hashtags, cuentas privadas, moderación, verificación de email, OAuth, notificaciones e
imágenes. De los bonus está hecho Docker Compose; para los hilos de respuestas solo está preparado el modelo de datos
(`parent_id`).

## Cómo se trabaja en este repo

- Golden rules: `.specify/memory/constitution.md`
- Flujo spec-driven: [GitHub Spec Kit](https://github.com/github/spec-kit) (`/speckit-*` en Claude Code)
- Multiagente con Orca: `docs/orca-lanes.md`
- Uso de IA: `AI_WORKFLOW.md`
