# Uso de IA en el desarrollo

Registro del proceso para la evaluación (Development process, 15 %) y base para el formulario de entrega.
Regla: la IA acelera la ejecución; diseño, revisión y criterios de aceptación los decide el ingeniero.

## Herramientas

| Herramienta | Para qué |
|---|---|
| Claude (claude.ai) | RFC, alternativas de diseño, scaffolding inicial del repo |
| Claude Code | Implementación por feature dentro de cada worktree |
| Orca | Orquestar varios agentes en paralelo, uno por git worktree, y revisar sus diffs |
| GitHub Spec Kit | Flujo spec-driven: constitution → specify → clarify → plan → tasks → analyze → implement |
| `/grill-me` (Matt Pocock) | Interrogar cada idea antes de escribir la spec, hasta no dejar decisiones implícitas |

## Flujo

RFC → `/grill-me` → spec (spec-kit) → plan con Constitution Check → tasks → implementación test-first por
incrementos → revisión del diff por el ingeniero (y un agente revisor con contexto limpio) → merge `--no-ff`.

## Qué no se delega

Manejo de passwords y tokens, autorización por recurso y modelo de datos: se escriben o revisan línea por línea.

## Bitácora

Formato: *qué se delegó · qué propuso la IA · qué cambié y por qué*.

### 2026-12-14 — Scaffolding (Fase 0)
- **Delegado**: estructura del monorepo, constitución (golden rules), contrato OpenAPI a partir del RFC, esqueleto
  Spring Boot con reglas ArchUnit, validador de contrato para tests de integración, esqueleto React con tests, CI.
- **Decisiones del ingeniero que la IA siguió**: monolito modular, fan-out on read, paginación por cursor,
  JWT + refresh token revocable (todas del RFC).
- **A revisar por el ingeniero**: migración inicial (`V2026_12_14_1700__init_schema.sql`), `SecurityConfig`
  (allowlist pública) y la convención de lecturas entre módulos de `docs/orca-lanes.md`.
- **La IA propuso X, lo cambié por Y**: _completar al revisar._

### 2026-12-14 — Constitución v1.1.0 (reglas verificables)
- **Delegado**: redactar reglas de diseño (SOLID aplicado), errores, logging con correlation id, REST, retry y
  formato, cada una con su mecanismo de verificación ([ArchUnit], [test], [CI], [review]); proponer los cambios
  al contrato (`Location`, `X-Request-Id`, `GET /tweets/{id}`) en un commit aparte.
- **La IA propuso X, lo cambié por Y porque…**: para la regla X.1 (inversión de dependencias) la IA propuso que
  los repositorios fueran interfaces planas (puertos) en `domain`, implementadas por Spring Data en
  `infrastructure`. Lo cambié por repositorios Spring Data en `infrastructure`, usados directamente por los
  servicios de `application`, porque `ArchitectureTest` ya exige que todo `Repository` viva en
  `infrastructure`. Además, en un MVP de 72 h, una capa de puertos por cada repositorio duplica interfaces sin
  beneficio: la interfaz de Spring Data ya es la abstracción, y los tests de integración corren contra
  PostgreSQL real con Testcontainers, no contra fakes del puerto. La regla quedó como "dirección de
  dependencias": `domain` no depende de nadie, y el acceso a datos crudo (`EntityManager`, `JdbcTemplate`)
  vive solo en `infrastructure`.
- **Otro ajuste**: la IA marcó `Problem.requestId` como obligatorio en el contrato antes de que existiera el
  filtro que lo genera. El validador de contrato hizo fallar `SmokeIT`, así que quedó opcional hasta el commit
  que agrega `RequestIdFilter`. Cada commit sigue compilando y pasando los tests.

### 2026-12-14 — Enforcement de la constitución v1.1.0
- **Delegado**: implementar el chequeo automático de las reglas nuevas, en commits separados y corriendo
  `./mvnw verify` y `npm test` después de cada uno: reglas ArchUnit (V.2, X.1–X.5, XIII.6), regla ESLint
  (X.7), Spotless y Prettier (cada uno con su commit `style:` de reformateo aparte), `RequestIdFilter`
  (XI.1, XI.2, V.5) con `requestId` obligatorio en el contrato, y la política `shouldRetry` (XIII).
- **Cómo se verificó que las reglas sirven**: antes de commitear las reglas ArchUnit se plantaron clases que
  las violaban; fallaron 11 de 11 (la de librerías de retry no se puede probar en rojo porque spring-retry no
  está en el classpath). Lo mismo con ESLint (4 de 4) y con `format:check`.
- **Errores de la IA que atraparon las herramientas**:
  - `retryDelay(failureCount, random = Math.random)`: TanStack Query llama `retryDelay(failureCount, error)`,
    así que el error habría entrado como fuente de jitter. Lo detectó `tsc`. Se separó en `backoffDelay(n,
    random)`, que se testea de forma determinística, y `retryDelay(n)`.
  - Un `@ValueSource` con `"x".repeat(65)`, que Java no acepta como valor de anotación: lo frenó el compilador
    antes de llegar a los tests.
- **Fuera de lane, en commits propios**: `fix(auth)` agrega `requestId` a los 401/403 de
  `ProblemSecurityHandlers` (4 líneas, sin tocar tokens ni autorización). El reformateo de Spotless también
  tocó `SecurityConfig` y `ProblemSecurityHandlers`, solo en el formato.
- **Pendiente**: XI.3 (access log), XI.5 (test de que no se loguean secretos, cuando exista login), XI.7
  (`X-Request-Id` desde el front) y XIII.4 (refresh único ante 401 y reintento de la request). Este último es
  código de auth: lo implementa la lane de auth y se revisa línea por línea.

### 2026-12-15 — Bug del scaffolding: errores de Spring MVC devueltos como 500 (detectado en 001-auth, Fase 4)
- **Origen**: el `GlobalExceptionHandler` que generó la IA en el scaffolding (Fase 0) tenía un catch-all
  `@ExceptionHandler(Exception.class)` que también atrapaba las excepciones propias de Spring MVC
  (`NoResourceFoundException`, `HttpRequestMethodNotSupportedException`, `HttpMediaTypeNotSupportedException`).
  Una ruta inexistente respondía 500 y se logueaba como ERROR con stack trace, contra las reglas V.4 y V.6.
  Ningún test lo cubría: los tests del handler probaban solo nuestras excepciones tipadas.
- **Cómo se detectó**: en la lane 001-auth, con los ITs de registro en rojo antes de que existiera el endpoint
  (respondían 500 en vez de 404), y al escribir el test de `SecurityConfig` para `getTweet`, que solo podía
  exigir "no 401" porque la ruta todavía no existe y devolvía 500.
- **Arreglo** (`fix(shared)`, commit aparte por ser archivo compartido): un handler para `ErrorResponse` que
  respeta su status y sus headers (`Allow` en el 405) y suma `title` y `requestId`. `SpringMvcErrorsIT` cubre
  404, 405 y 415 (vistos en rojo con 500); el test de `getTweet` ahora exige 404.
- **Lección**: un catch-all necesita un test que pruebe qué **no** debe atrapar.

### 2026-12-15 — 001-auth: implementación (`/speckit-implement`, PR #2)
- **Delegado**: las 64 tareas de `specs/001-auth/tasks.md`, en la worktree `001-auth`, test primero y un commit por
  tarea o grupo chico. El agente frenó al final de cada fase (diff + `./mvnw verify` + `npm test`) y antes de
  commitear cada tarea 🔍 (passwords, tokens, autorización, migración, `SecurityConfig`), que el ingeniero revisó
  línea por línea.
- **Lo que cambió el ingeniero en las revisiones 🔍**:
  - la migración pasó de `V2026_12_15_1000` a `V2026_12_14_2230`: un timestamp en el futuro rompe el orden de
    Flyway frente a las migraciones de otras lanes;
  - pidió `RefreshTokenRepositoryIT` para las queries `@Modifying` de rotación y revocación, visto en rojo con las
    guardas del `WHERE` quitadas;
  - `JwtService.verify` se queda con `Optional<UUID>`: el 401 no distingue vencido de inválido;
  - **Q24**: todo 401 de refresh borra la cookie (con su `feat(api)` previo) y el WARN de reuso solo sale si se
    revocó algo, así que el mismo token robado presentado dos veces da una sola alarma;
  - si el refresh del arranque falla por red o 5xx, `AuthProvider` muestra un error con "Reintentar" en vez de
    mandar a `/login` con una cookie quizá válida (agregado a Q17);
  - en shared: el arreglo del 500 de los errores de Spring MVC (ver la entrada anterior) y
    `ContractValidator.responseMatches()`, para que los tests de 400 también validen la respuesta contra el contrato;
  - correcciones de las specs: el escenario 5 de US1 era imposible de cumplir (8 caracteres no llegan a 72 bytes),
    el texto de T004 contradecía data-model.md y faltaba una tarea para los asserts de `AuthLogoutIT` que
    necesitaban `/auth/refresh` (T064).
- **Lo que encontró el agente y el ingeniero aprobó** (anotado en `decisions.md`, H1–H3):
  - H1: las queries `IgnoreCase` de Spring Data usan `upper()` y no aprovechan los índices `lower(...)`;
  - H2: `verifyWith(key)` aceptaba HS384 con un secreto de 48 bytes o más; se fija HS256 (probado con un mutante);
  - H3: un token sin `sub` daba un NPE que terminaba en 500; visto en rojo antes del arreglo.
- **Errores del agente que atraparon los tests**:
  - `rotate` leía el reloj dos veces, y `revoked_at` del token viejo no coincidía con `created_at` del sucesor;
    lo detectó `AuthRefreshIT`;
  - un test de `toString` buscaba la palabra `"access"`, que también es parte del nombre del campo
    `accessToken=***`;
  - una corrida "en rojo" falló por una migración vieja que seguía en `target/`, no por el test: se repitió con
    `clean` antes de darla por válida.
- **Cómo se verificó que los tests prueban algo**: además de verlos en rojo antes de implementar, mutantes a
  mano: sin las guardas del `UPDATE` (rotación doble), sin el pin de HS256, sin registrar el filtro JWT, con un
  WARN incondicional, sin lock compartido entre pestañas (caso de control en `twoTabs.test.ts`), una clase
  plantada para la regla ArchUnit y dos fugas plantadas para `AuthLoggingIT` (en una worktree aparte).
- **Del grill**: las decisiones marcadas "(ingeniero)" en `specs/001-auth/decisions.md` son agregados del
  ingeniero a lo que propuso la IA (reglas del refresh en el front, CHECK de consistencia de la migración, test de
  logout sin WARN, validación de `next`, entre otros).
- **Fuera de lane, en commits propios**: contrato (dos `feat(api)`), `shared/config/ClockConfig`,
  `shared/error` (`ConflictException` con `errors[]`, el fix del 500), `shared/web/Viewer`, `ContractValidator`,
  `SecurityConfig`, `@ConfigurationPropertiesScan` en `XChallengeApplication`, `docker-compose.yml`
  (`COOKIE_SECURE`) y `docs/orca-lanes.md` (frontend-shell valida `next` con `safeNext`).

### 2026-12-16 — 007-frontend-shell: tests de una carrera que no probaban nada (T005)
- **Qué pasó**: login y registro tienen que esperar el lock de sesión, porque el 401 tardío de un refresh borra la
  cookie recién creada (Q4). La IA escribió los tests de esa carrera primero y los vio en rojo, pero el rojo era
  `login is not a function`: fallaban porque el método no existía, no porque hubiera una carrera. Con la
  implementación pasaron a verde.
- **Cómo se detectó**: con un mutante que saca el login del lock. Los dos tests de la carrera **siguieron en verde**;
  solo falló el del tope de 8 s, por otro motivo. El test soltaba el 401 retenido apenas arrancaba el login, así que
  el 401 llegaba primero con lock o sin él.
- **Arreglo**: antes de soltar el 401, el test espera dos viajes completos de otros requests, sin sleeps. Un login que
  no respeta el lock tiene tiempo de terminar antes, y entonces el 401 le borra la cookie. Con el mismo mutante ahora
  fallan los dos.
- **Lección**: "lo vi en rojo" no alcanza si el rojo es porque falta el código. En concurrencia, el test vale cuando
  falla al quitar la protección, no cuando falla al no existir la función.

### 2026-12-16 — 007-frontend-shell: implementación (`/speckit-implement`)
- **Delegado**: T001 a T035 y T037 de `specs/007-frontend-shell/tasks.md`, test primero. T036 (Safari) es del ingeniero.
- **Cómo se revisó**: hasta T008 el agente frenó en cada 🔍. Desde T009 el ingeniero le pidió seguir sin frenar y anotar
  cada decisión en `specs/007-frontend-shell/review-notes.md`, para revisar todo junto al final.
- **Lo que cambió el ingeniero**: `expired` solo si había un usuario, la detección de errores de red en un solo lugar, el
  E2E a 320 px en Chromium y WebKit, y dejar anotado el riesgo aceptado de "Reintentar".
- **Lo que encontraron los navegadores y no los tests de jsdom**:
  - un nombre largo estiraba el menú a 530 px en una pantalla de 320, y los links de visitantes llegaban a 363 px;
  - si la pestaña se cierra apenas se hace clic en "Cerrar sesión", en Chromium el logout no llega al servidor. Queda
    abierto, con opciones en `review-notes.md`.
- **Errores del agente**:
  - la primera versión del E2E de 320 px comparaba contra `window.innerWidth`, que un teléfono agranda cuando el contenido
    no entra: en el proyecto mobile pasaba con el bug presente. Ahora compara también contra 320;
  - agregó `keepalive` para el logout perdido antes de medir, y no lo resolvía. Se midió con y sin la opción y quedó
    anotado qué prueba y qué no;
  - supuso un bug de autocompletado que no existía; el test lo mostró.
- **Lección**: jsdom no calcula layout ni cierra pestañas. Para esas dos cosas hace falta un navegador, y un E2E también
  hay que verlo en rojo en cada proyecto.
