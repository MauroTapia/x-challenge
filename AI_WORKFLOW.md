# Uso de IA en el desarrollo

Registro del proceso para la evaluación (Development process, 15 %) y base para el formulario de entrega.
Regla: la IA acelera la ejecución; diseño, revisión y criterios de aceptación los decide el ingeniero.

## Herramientas

| Herramienta | Para qué |
|---|---|
| Claude (claude.ai) | RFC, alternativas de diseño, scaffolding inicial del repo. Revisor cruzado: le pasaba cada reporte de los agentes de Claude Code y me marcaba riesgos y alternativas; yo decidía |
| Claude Code | Implementación por feature dentro de cada worktree |
| Orca | Orquestar varios agentes en paralelo, uno por git worktree, y revisar sus diffs |
| GitHub Spec Kit | Flujo spec-driven: constitution → specify → clarify → plan → tasks → analyze → implement |
| `/grill-me` (Matt Pocock) | Interrogar cada idea antes de escribir la spec, hasta no dejar decisiones implícitas |

## Flujo

RFC → `/grill-me` → spec (spec-kit) → plan con Constitution Check → tasks → implementación test-first por
incrementos → revisión del ingeniero (con qué profundidad, en "Qué no se delega") → merge `--no-ff`. Por el plazo, 002–005
fueron sin `/grill-me`, y 008 y 009 sin spec-kit.

Los reportes de los agentes los revisaba con un segundo Claude en el chat, con contexto limpio, que no había escrito el
código.

## Qué no se delega

La regla con la que empecé: passwords y tokens, autorización por recurso y modelo de datos se escriben o revisan línea por
línea. Por el plazo no la apliqué igual en todo el proyecto:

| Qué | Cómo lo revisé |
|---|---|
| 001-auth | Línea por línea: el agente frenaba en cada tarea 🔍 y no commiteaba sin mi OK |
| 007, núcleo de la sesión del front (T002–T008: lock, login, renovación, reenvío de requests, logout) | Igual que 001 |
| 007, resto (desde T009) | Sin frenar entre tareas, con las decisiones anotadas en `review-notes.md` |
| 002–005, 008 y 009 | Los puntos de riesgo: la autorización del borrado con su test de 403, las migraciones y el seed. El resto lo aprobé apoyado en los tests, los mutantes y la prueba de integración |

Es un tradeoff consciente: puse la revisión más cara donde un error compromete cuentas, y en el resto confié en controles
automáticos (contrato, ArchUnit, `TableOwnershipTest`, cobertura) más una revisión dirigida. El costo es que en esas lanes
puede haber decisiones de diseño que no miré en detalle; están todas en el `decisions.md` de cada una.

## La IA propuso X, lo cambié por Y

Los casos que más pesaron. El detalle está en la bitácora y en `decisions.md`. Varias de estas correcciones las propuso el
Claude revisor; las evalué y las decidí yo.

| Dónde | La IA propuso o hizo | Lo cambié por | Por qué |
|---|---|---|---|
| Constitución, X.1 | Interfaces de repositorio en `domain`, implementadas en `infrastructure` | Repositorios Spring Data en `infrastructure` | La interfaz de Spring Data ya es la abstracción; otra capa solo duplicaba |
| 001, Q8 | No arrancar si `JWT_SECRET` era el valor de ejemplo (`change-me`) | Un secreto de desarrollo en `.env.example` y el README que explica cómo generar uno | Rompía `cp .env.example .env && docker compose up` |
| 001, migración | Versión `V2026_12_15_1000`, en el futuro | `V2026_12_14_2230` | Un timestamp futuro rompe el orden de Flyway frente a las otras lanes |
| 001, T009–T010 | Entidad y repositorio de refresh tokens sin test propio en ese commit | `RefreshTokenRepositoryIT` en el mismo commit, visto en rojo | Las guardas de la rotación quedan probadas antes de construir encima |
| 001, Q24 | Un WARN cada vez que aparecía un token ya rotado | Un WARN solo si se revocó algo, y la cookie se borra en todo 401 de refresh | El mismo robo disparaba alarmas repetidas |
| 001, Q17 | Arranque con la red caída: quedar anónimo e ir a `/login` | Un estado de error con "Reintentar" | La cookie podía seguir siendo válida |
| 001, Q17 | `safeNext` existía, pero nada obligaba a las pantallas a usarlo | Una regla en `docs/orca-lanes.md`, y en 007 se aplica al redirigir, no solo al leer `next` | Evitar un open redirect en la lane siguiente |
| 001, Q10 | Cookie `Secure` también en el stack local; Safari quedaba para probar a mano | `COOKIE_SECURE=false` en local, `true` por defecto en el backend, y WebKit en el CI | Safari descarta la cookie en `http://localhost`: cada recarga cerraba la sesión |
| 007, H1 | Tras un 401, el cliente reenviaba el request con el token del momento. La IA encontró su propio bug al planificar 007 | Cada request guarda de quién es y no se reenvía si cambió el usuario, con test del caso A → B | Un POST de A podía enviarse como B |
| 007, T004 | Avisar "sesión vencida" también al arrancar sin sesión, y que `AuthProvider` lo ignorara | `expired` solo si había un usuario en esa pestaña | Quien escucha la sesión no tiene que conocer una excepción |
| Scaffolding | Un catch-all que devolvía 500 para rutas inexistentes | Un handler que respeta 404, 405 y 415, con tests | Ocultaba errores del cliente como fallas del servidor |
| 007, Q16 | Un logout que se perdía si la página se iba enseguida, documentado con opciones pero sin resolver | Arreglarlo antes de entregar, con un E2E | En una computadora compartida deja la cuenta abierta |

## Bitácora

Formato: *qué se delegó · qué propuso la IA · qué cambié y por qué*.

### 2026-12-14 — Scaffolding (Fase 0)
- **Delegado**: estructura del monorepo, constitución (golden rules), contrato OpenAPI a partir del RFC, esqueleto
  Spring Boot con reglas ArchUnit, validador de contrato para tests de integración, esqueleto React con tests, CI.
- **Decisiones del ingeniero que la IA siguió**: monolito modular, fan-out on read, paginación por cursor,
  JWT + refresh token revocable (todas del RFC).
- **A revisar por el ingeniero**: migración inicial (`V2026_12_14_1700__init_schema.sql`), `SecurityConfig`
  (allowlist pública) y la convención de lecturas entre módulos de `docs/orca-lanes.md`.
- **La IA propuso X, lo cambié por Y**: el manejador de errores convertía en 500 cualquier ruta inexistente. Se detectó en
  001-auth y pedí corregirlo (ver la entrada del 2026-12-15).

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

### 2026-12-16 — 003-tweets: spec, plan e implementación de punta a punta
- **Delegado**: toda la feature de backend (`/speckit-specify` → `plan` → `tasks` → `analyze` → `implement`) sin frenar
  entre tareas, por pedido del ingeniero. También la autorización por recurso, que esta vez se escribió sin revisión previa:
  cada punto quedó en `specs/003-tweets/review-notes.md` para revisarlo línea por línea antes del merge.
- **Decisiones que tomó el agente** (D1–D15 en `specs/003-tweets/decisions.md`, pendientes de revisión). Las de más peso:
  repetir el borrado propio da 204 y no 404 (XII.5); un tweet ajeno ya borrado da 404 y no 403, para no revelar que
  existió; los 280 se cuentan en caracteres Unicode y no con `@Size`, que cuenta cada emoji como dos.
- **Lo que encontró el agente**:
  - el contrato no declaraba el 400 que el servidor ya devolvía por cursor, `limit` o id inválidos (XII.8);
  - un cursor fabricado con una fecha imposible pasaba `CursorCodec` y habría terminado en 500 en PostgreSQL; visto en rojo
    en el codec y arreglado en `shared` para todas las lanes;
  - `SpringMvcErrorsIT` usaba `GET /tweets/{id}` como ruta inexistente: con el endpoint nuevo habría seguido verde sin
    probar nada.
- **Errores del agente que atraparon los tests**: los tests de log buscaban el texto del tweet en toda la salida y pasaban
  aislados, pero fallaban en la suite completa, porque `AuthLoggingIT` deja Spring Web en DEBUG para el resto de la JVM y
  ahí Spring imprime los bodies. Ahora miran solo la línea de nuestro servicio.
- **Cómo se verificó**: tests en rojo antes de implementar, 11 mutantes a mano (todos detectados) y el `EXPLAIN` de la lista
  sobre 100.000 tweets.
- **Qué revisé y aprobé**: no cambié el código. Antes del merge pedí ver `TweetCommandService.delete` completo y el test
  del 403 con un tweet ajeno, y aprobé que un tweet ajeno ya borrado dé 404 para no revelar que existió (D3). También
  aprobé el diff del contrato con los 400 que faltaban (D7) y autoricé regenerar `schema.d.ts`, que la lane no tocaba por
  ser frontend. El resto de D1–D15 lo acepté sin revisarlo línea por línea.
- **Lo que agregué**: pedí que la regla de contar puntos de código (D4) valiera también para las pantallas:
  `[...texto].length`, no `.length`. Quedó en `docs/orca-lanes.md` antes de empezarlas.

### 2026-12-16 — 004-social: follows y likes (spec e implementación)
- **Delegado**: la feature completa de backend, de `/speckit-specify` a `/speckit-implement`, sin frenar entre tareas.
  A diferencia de 001-auth no hubo grill: el ingeniero fijó alcance y reglas, y autorizó a escribir autorización y
  migraciones con la condición de anotar cada una en `specs/004-social/review-notes.md`.
- **Decisiones que tomó la IA** (D1–D11 en `specs/004-social/decisions.md`), pendientes de la revisión del ingeniero.
  Las que más conviene mirar: el 400 que faltaba en cuatro operaciones del contrato (D2) y los índices nuevos (D7).
- **Lo que encontró `/speckit-analyze`**: `CursorCodec`, escrito en el scaffolding, aceptaba fechas que PostgreSQL no
  puede guardar; un cursor fabricado daba 500. Visto en rojo antes del arreglo (D11). Afectaba a todas las listas.
- **Cómo se verificó que los tests prueban algo**: cada IT visto en rojo antes de implementar, y 7 mutantes a mano
  (conflicto, tweet borrado, desempate del cursor, seguidor y seguido invertidos); fallaron los 7.
- **Fuera de lane, en commits propios**: contrato (`feat(api)`) y `shared/pagination/CursorCodec` (`fix(shared)`).
- **Qué revisé y aprobé**: no cambié el código. Antes de autorizar el merge pedí el diff del contrato, con los 400 de las
  listas y de like/unlike (D2), y qué hacía la migración: dos índices en el orden del cursor, que reemplazan a
  `follows_followee_idx`, sin tocar columnas ni claves (D7). El resto de D1–D11 lo acepté sin revisarlo línea por línea.

### 2026-12-16 — 002-profile-search: de la spec a la implementación en una sola corrida
- **Delegado**: todo el flujo spec-kit (specify, plan, tasks, analyze, implement) sin frenar entre tareas, solo backend. A
  diferencia de 001-auth, el ingeniero autorizó de antemano la autorización y las migraciones; a cambio, el agente anotó
  cada una en `specs/002-profile-search/review-notes.md` para revisarlas línea por línea antes del merge.
- **Sin grill**: las dudas se resolvieron con la opción más simple que cumple el contrato, la constitución y el RFC, y
  quedaron en `decisions.md` (D1–D13).
- **Lo que encontró `/speckit-analyze`**: faltaba llamar dos veces a los `GET` en sus tests (XII.5), y el 403 al editar un
  perfil que pide la regla IV es inalcanzable con `/users/me` (D10).
- **Lo que atraparon los tests**:
  - el validador de contrato no podía aceptar ningún `UserProfile`, porque el esquema es un `allOf`. Se configuró para
    fusionarlo en vez de ignorar los campos de más, que habría dejado pasar un `email` filtrado;
  - un test pedía 404 para el username `%`, pero el firewall de Spring Security responde 400 antes de llegar al
    controller: se cambió el caso.
- **Errores que se evitaron al diseñar, cada uno con su test**: `_` como comodín en la búsqueda (es válido en un username),
  emojis contados como dos caracteres, y dos 500 posibles (carácter NUL y cursor con una fecha imposible).
- **Verificación**: cada test visto en rojo antes del código, planes de ejecución con 100 000 usuarios (`research.md`) y
  el quickstart contra la aplicación levantada.
- **Fuera de lane, en commits propios**: `CursorCodec` y `ContractValidator`.
- **La IA propuso X, lo cambié por Y**: la lane creó su migración con la versión `V2026_12_16_0845`, la misma que eligió
  004-social. Flyway rechaza dos versiones iguales y git no lo marca como conflicto. El agente coordinador lo detectó antes
  de integrar y autoricé renombrarla a `V2026_12_16_0900`, después de confirmar que quedaba detrás de la de 004.
- **Qué revisé y aprobé**: qué hace esa migración, un índice para el orden de la búsqueda (D1, D2). El resto de D1–D13 lo
  acepté sin revisarlo línea por línea. El 403 de la regla IV lo
  cerré así: con `/users/me` es imposible por construcción, y hay un test que lo prueba (D10).

### 2026-12-16 — 005-timeline-seed: timeline y seed
- **Delegado**: la feature entera, de la spec a la implementación, sin frenar entre tareas. El ingeniero fijó el
  alcance y las reglas y revisa al final, con `specs/005-timeline-seed/review-notes.md` como guía.
- **Decisiones que tomó la IA** (`specs/005-timeline-seed/decisions.md`, D1–D7): la principal es que el seed es un script
  SQL fuera de los módulos, porque ningún módulo puede escribir tablas ajenas y los de tweets y social todavía no
  estaban en la rama.
- **Lo que encontró la IA**: un cursor manipulado con una fecha imposible pasaba el `CursorCodec` compartido y llegaba a
  la query, que PostgreSQL rechaza. Se arregló en `shared`, en un commit aparte.
- **Cómo se verificó**: tests en rojo antes de implementar; un mutante del keyset sin desempate por `id`, que atrapa el
  test de timestamps repetidos; `EXPLAIN ANALYZE` con 200 000 tweets; y `seed.sh` contra un compose real.
- **Qué revisé y aprobé**: no cambié el código. Acepté que `scripts/seed.sql` escriba tablas de varios módulos y pedí
  anotarlo en D1 como excepción justificada, solo para ese script. La IA había descartado un `CommandLineRunner` en Java
  (rompe la regla o la esquiva) y un script contra la API (no sería idempotente). El resto de D1–D7 lo acepté sin
  revisarlo línea por línea.

### 2026-12-16 — Integración de 003, 004, 002 y 005
- **Un bug del scaffolding que encontraron las cuatro lanes por separado**: `CursorCodec` aceptaba fechas que PostgreSQL
  no puede guardar, y un cursor fabricado terminaba en 500 en vez de 400. Cada agente lo corrigió en `shared` en un
  commit propio. Al integrar quedó la versión de 003 (1970–9999), con el test de bordes de 005. Para la próxima: un
  arreglo en `shared` se mergea primero a `main` y las demás lanes rebasean.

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
  - si la pestaña se cierra apenas se hace clic en "Cerrar sesión", en Chromium el logout no llega al servidor. Se
    resolvió al cierre (ver la última entrada).
- **Errores del agente**:
  - la primera versión del E2E de 320 px comparaba contra `window.innerWidth`, que un teléfono agranda cuando el contenido
    no entra: en el proyecto mobile pasaba con el bug presente. Ahora compara también contra 320;
  - agregó `keepalive` para el logout perdido antes de medir, y no lo resolvía. Se midió con y sin la opción y quedó
    anotado qué prueba y qué no;
  - supuso un bug de autocompletado que no existía; el test lo mostró.
- **Lección**: jsdom no calcula layout ni cierra pestañas. Para esas dos cosas hace falta un navegador, y un E2E también
  hay que verlo en rojo en cada proyecto.

### 2026-12-16 — 009-screens-users: Buscar, Perfil y `UserRow` (sin spec-kit)
- **Delegado**: los hooks de usuarios en `src/api`, `UserRow` con el botón de seguir, la página Buscar y la página Perfil
  con sus pestañas. Sin spec-kit, por pedido del ingeniero. Lo aprobó apoyado en los tests y la
  prueba de integración, sin revisarlo línea por línea.
- **Lo que decidió el agente**:
  - las listas devuelven `UserSummary`, sin `followedByMe`, así que cada fila pide el perfil de ese usuario: hasta 20
    requests por página con sesión abierta. La alternativa es sumar `followedByMe` a los items de `UserPage`, que
    cambia el contrato y los módulos `users` y `social`;
  - al dejar de seguir a alguien desde tu lista de Seguidos, la fila queda hasta que volvés a entrar, para poder deshacer;
  - la búsqueda se manda con Enter y vive en la URL (`?q=`); las pestañas también (`?tab=`);
  - los hooks toman el cliente de `ApiContext`, para que los tests usen el de su pestaña. No se tocó el código de auth.
- **Cómo se verificó**: Vitest con un servidor falso de usuarios que recuerda quién sigue a quién, y dos mutantes (doble
  clic y la fila que desaparece) que hacen fallar su test. Después, contra la API real en Docker, un recorrido descartable
  con Playwright a 320 px en Chromium y WebKit: buscar, seguir, ver la lista, dejar de seguir y editar la bio.
- **Errores del agente**: montó el test de Buscar sin `SessionGate`; la página se montaba dos veces y fallaron 4 tests. La
  app siempre la monta adentro.

### 2026-12-16 — 008-screens-tweets: TweetCard, TweetList, Compose e Inicio
- **Delegado**: las pantallas de tweets, sin spec-kit por decisión del ingeniero, con el alcance dado en el prompt.
  Las aprobó apoyado en los tests y la prueba de integración, sin revisarlas línea por línea.
- **Decisiones del agente**:
  - al publicar, dar like o borrar se corrigen las listas ya cargadas en vez de volver a pedir todas las páginas. Antes se
    cancelan los pedidos en vuelo: si no, la página que estaba cargando pisa el cambio y un tweet borrado reaparece;
  - borrar pide confirmación en el lugar, y un 404 al borrar cuenta como borrado;
  - el visitante ve los likes como un link a `/login`, que vuelve a la misma página.
- **Cómo se verificó**: los tests de esa carrera se probaron con un mutante (sin la cancelación fallan los dos). Además,
  crear, like, borrar y scroll contra el backend real con el seed, en Chromium a 320 y 1280 px.

### 2026-12-16 — Cierre: pantallas integradas, logout que se perdía y E2E de auth
- **Integración de 008 y 009**: faltaba lo que ninguna lane podía hacer sola (tweets en el perfil, contador de tweets y
  timeline después de seguir a alguien). El test del timeline pasaba sin el cambio, porque el caché de los tests vencía al
  instante y el de la app a los 30 s: se igualó, y entonces falló como debía.
- **Logout**: primero acepté el riesgo y después pedí arreglarlo. Mi propuesta era `keepalive: true`; el agente mostró que
  ya estaba puesto y que no alcanzaba, porque el request todavía esperaba el lock cuando la página se iba. Quedó una marca
  de logout pendiente que la página siguiente termina (Q16 de 007).
- **Cómo se verificó**: tests unitarios y E2E vistos en rojo (en Chromium fallaban navegar y cerrar la pestaña), y después
  72 corridas de 72 en verde en desktop, mobile y WebKit.
