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
