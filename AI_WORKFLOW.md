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
