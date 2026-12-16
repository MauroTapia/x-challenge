# RFC — Twitter clone (The Flock AI Verified)

Dec 10, 2026 · @Mauro

## Contexto y objetivo

Construir un MVP funcional de una red social tipo Twitter (full-stack, stack libre) para el challenge **AI Verified** de The Flock, priorizando un núcleo pequeño, bien diseñado y testeado por sobre muchas features a medias.

El plazo es de 72 horas corridas desde que se recibe el enunciado. Evalúan el resultado y todo el proceso de desarrollo: historial de commits sin squash, progresión lógica y uso de herramientas de IA agénticas. La rúbrica guía las prioridades de este RFC:

| Criterio | Peso | Qué evalúan |
| --- | --- | --- |
| Functionality | 25 % | Todas las features requeridas funcionan; la app se usa de punta a punta |
| Testing | 25 % | Cobertura backend 85 %+ (mínimo exigido 80 %), tests de front con sentido, tests que validan lógica |
| Code quality | 20 % | Código limpio, consistente y organizado; patrones acordes al stack |
| Development process | 15 % | Historial coherente, progresión lógica, evidencia de buen uso de IA |
| Documentation | 10 % | README con Runbook operativo, decisiones de arquitectura, setup claro |
| Bonus features | 5 % | Features opcionales bien implementadas |

Testing pesa lo mismo que funcionalidad: los tests se escriben junto con cada feature, no al final.

**Criterios de éxito del entregable**

- Todas las features requeridas (sección 4 del enunciado) funcionan de punta a punta, también en mobile.
- El proyecto arranca siguiendo el Runbook sin ninguna intervención manual extra (si no, descuentan de Functionality).
- Cobertura backend de 85 % o más, con un E2E del flujo de auth y tests de front para login, crear tweet y follow.
- Historial en `main` con commits chicos y progresivos, y el proceso de IA documentado.

## Requisitos del enunciado y preguntas abiertas

El enunciado responde casi todas las preguntas iniciales. Queda una abierta: el momento exacto en que arrancan las 72 horas.

| Tema | Qué fija el enunciado | Decisión en este RFC |
| --- | --- | --- |
| Stack | Libre; al menos un backend con base relacional (PostgreSQL o SQLite) y un frontend web; justificar en el README | Spring Boot + PostgreSQL + React |
| Auth | Propia, sin Firebase ni Supabase Auth; registro con email + password, login, logout y rutas protegidas | JWT + refresh token revocable |
| Perfil | Username único, bio y avatar placeholder | Avatar generado por iniciales |
| Tweets | Crear (máx. 280), borrar los propios, timeline cronológico de seguidos, paginación o scroll infinito | Paginación por cursor + scroll infinito |
| Social | Follow/unfollow, like/unlike con contador visible, listas de seguidores y seguidos en el perfil | Endpoints idempotentes |
| Búsqueda | Usuarios por nombre o username | `ILIKE` con índice trigram |
| Responsive | Mobile-first; breakpoints < 640, 640–1024 y > 1024 px | Tailwind (`sm` = 640, `lg` = 1024) |
| Seed | Al menos 10 usuarios con tweets, follows y likes cruzados; contenido visible apenas se corre | Seed idempotente con un comando |
| Repo | Público o compartido, sin squash, entregado en `main` o `master` | Repo público, rama `main` |
| Plazo | 72 horas corridas; una extensión se pide antes | Plan por bloques (ver Plan de ejecución) |
| Bonus features | Elegir al menos una o dos: tiempo real (WebSockets o SSE), subida de imágenes, hilos de replies, notificaciones (ambigua a propósito) y Docker Compose que levante todo el stack | **Docker (ya cubierto por docker compose) + hilos de replies (el modelo ya tiene parent\_id); si sobra tiempo, timeline en tiempo real con SSE. Se descartan imágenes y notificaciones** |

## Alcance del MVP

El MVP es exactamente la sección 4 del enunciado: auth, perfil, tweets, timeline, social, búsqueda y responsive. Las bonus features se eligen solo cuando todo lo requerido está terminado y testeado.

**User stories requeridas**

1. Como visitante, me registro con email y password, inicio sesión y cierro sesión.
2. Como visitante, no puedo publicar, seguir ni dar like sin una sesión válida.
3. Como usuario, tengo un perfil con username único, bio y avatar placeholder, y puedo editar mi bio.
4. Como usuario, publico un tweet de hasta 280 caracteres y borro los míos.
5. Como usuario, veo mi timeline con los tweets de quienes sigo, en orden cronológico y con scroll infinito.
6. Como usuario, sigo y dejo de seguir a otros usuarios.
7. Como usuario, doy y quito like, y veo el contador de likes en cada tweet.
8. Como usuario, veo en un perfil sus tweets y las listas de seguidores y seguidos.
9. Como usuario, busco usuarios por nombre o username.
10. Como usuario, uso todo lo anterior cómodamente desde el celular.

**Bonus (5 % de la nota):** de la lista de la sección 6 se eligen Docker Compose (ya cubierto) e hilos de replies; si sobra tiempo, timeline en tiempo real con SSE.

**Fuera de alcance:** mensajes directos, retweets, hashtags, cuentas privadas, moderación, verificación de email y OAuth. Notificaciones y subida de imágenes son opciones de bonus de la sección 6 que se descartan.

## Arquitectura y stack

Monolito modular en Spring Boot detrás de una SPA en React, con PostgreSQL como única fuente de verdad. Para un MVP evaluado por velocidad y criterio, un monolito bien separado en capas es más defendible que microservicios.

*Diagram: Tres piezas que levantan con un solo docker compose (arquitectura · 3 piezas en docker compose)*

El front solo habla con la API por REST; la API es stateless y toda la persistencia vive en Postgres.

| Capa | Elección | Por qué |
| --- | --- | --- |
| Backend | Java 21 + Spring Boot 3, Spring Data JPA | Es el stack del puesto y donde más rápido y sólido trabajo |
| Base de datos | PostgreSQL 16 + Flyway | Relacional encaja con follows y likes; migraciones versionadas |
| Frontend | React + Vite + TypeScript, TanStack Query, Tailwind | Rápido de armar; TanStack Query resuelve caché y scroll infinito |
| Infra local | Docker Compose | Levanta todo con un comando |
| Paquetes del backend | Por feature: `auth`, `users`, `tweets`, `social` (follows y likes), `timeline` | Cada módulo con controller, service y repository; fácil de extraer después |

Se descartó Next.js con API routes: un backend Java separado muestra mejor el perfil buscado (Backend Java/Spring).

## Modelo de datos

Cinco tablas en PostgreSQL cubren todo el MVP. Las replies son tweets con `parent_id`, así un solo modelo sirve para posts y respuestas. Los contadores se calculan con queries en el MVP; si hace falta, se desnormalizan después.

| Tabla | Columnas principales | Restricciones e índices |
| --- | --- | --- |
| `users` | id (UUID), username, email, password\_hash, display\_name, bio, created\_at | username y email únicos |
| `tweets` | id (UUID), author\_id, content (≤ 280), parent\_id (nullable), created\_at, deleted\_at | índice (author\_id, created\_at DESC); índice en parent\_id |
| `follows` | follower\_id, followee\_id, created\_at | PK compuesta (follower\_id, followee\_id); check follower ≠ followee; índice en followee\_id |
| `likes` | user\_id, tweet\_id, created\_at | PK compuesta (user\_id, tweet\_id) para que el like sea idempotente |
| `refresh_tokens` | id, user\_id, token\_hash, expires\_at, revoked\_at | índice en user\_id |

El borrado de tweets es lógico (`deleted_at`) para no romper hilos de replies. Las migraciones se versionan con Flyway.

## API

API REST bajo `/api/v1`, JSON, documentada con OpenAPI (springdoc + Swagger UI). Los errores siguen el formato RFC 7807 (Problem Details). Las listas usan paginación por cursor: `?cursor=<opaco>&limit=20`, y la respuesta trae `nextCursor`.

| Método | Ruta | Descripción | Auth |
| --- | --- | --- | --- |
| POST | `/auth/register` | Crea el usuario (email, password, username) y abre sesión | No |
| POST | `/auth/login` | Devuelve access token y setea la cookie del refresh token | No |
| POST | `/auth/refresh` | Rota el refresh token | Cookie |
| POST | `/auth/logout` | Revoca el refresh token y borra la cookie | Sí |
| GET / PATCH | `/users/me` | Perfil propio; editar nombre y bio | Sí |
| GET | `/users/{username}` | Perfil público con contadores y avatar placeholder | No |
| GET | `/users?q=` | Busca por nombre o username | No |
| GET | `/users/{username}/tweets` | Tweets del usuario, paginados | No |
| GET | `/users/{username}/followers` | Lista de seguidores, paginada | No |
| GET | `/users/{username}/following` | Lista de seguidos, paginada | No |
| POST / DELETE | `/users/{username}/follow` | Seguir / dejar de seguir (idempotente) | Sí |
| POST | `/tweets` | Publica un tweet (máx. 280 caracteres) | Sí |
| DELETE | `/tweets/{id}` | Borra un tweet propio (403 si es ajeno) | Sí |
| POST / DELETE | `/tweets/{id}/like` | Like / unlike (idempotente) | Sí |
| GET | `/timeline` | Home timeline paginado | Sí |

Las replies (`parentId` y `/tweets/{id}/replies`) quedan como bonus: el modelo de datos ya las soporta.

El detalle de cada contrato (request, response, códigos de error y criterios de aceptación) va en la spec, no en este RFC.

## Decisiones clave y alternativas

**Timeline: fan-out on read.** El timeline se arma al pedirlo, con una query sobre `tweets` filtrada por los usuarios que sigo (join con `follows`) y ordenada por `(created_at, id)`. Es simple, siempre está consistente y rinde bien a la escala del MVP gracias al índice (author\_id, created\_at).

| Opción | A favor | En contra | Decisión |
| --- | --- | --- | --- |
| Fan-out on read | Simple, sin infraestructura extra, sin inconsistencias | Se degrada con usuarios que siguen a miles de cuentas | **Elegida para el MVP** |
| Fan-out on write | Lecturas O(1) desde un timeline precalculado (Redis) | Escrituras caras con cuentas de muchos seguidores; más piezas | Evolución futura |
| Híbrido (como Twitter) | Write para cuentas normales, read para celebridades | Complejidad alta | Mencionado como norte |

**Paginación por cursor, no por offset.** El cursor codifica `(created_at, id)` del último elemento. Evita duplicados o saltos cuando entran tweets nuevos mientras scrolleás, y la query usa el índice sin `OFFSET`.

**Auth propia: JWT de acceso corto + refresh token revocable.** El enunciado prohíbe soluciones de terceros, así que la auth se implementa con Spring Security. El access token dura 15 minutos y viaja en `Authorization: Bearer`. El refresh token va en una cookie httpOnly, se guarda hasheado en la base y se rota en cada uso. El **logout** revoca el refresh token, y el access token vence solo en minutos. Passwords con BCrypt.

**Idempotencia en follow y like.** POST repetido no duplica (PK compuesta + `ON CONFLICT DO NOTHING`), y DELETE sobre algo inexistente devuelve 204. El front puede reintentar sin miedo.

**Validación y errores.** Bean Validation en los DTOs y un `@ControllerAdvice` que mapea todo a Problem Details, con códigos claros (400, 401, 403, 404, 409).

## Testing, calidad y entrega

Testing vale 25 % de la nota, así que cada feature entra a `main` con sus tests en el mismo bloque de commits. JaCoCo corta el build si la cobertura del backend baja de 85 % (el enunciado exige 80 %).

| Nivel | Qué cubre | Herramientas |
| --- | --- | --- |
| Unitarios (backend) | Modelos y validaciones: largo del tweet, formato de email, username único, cursor | JUnit 5, AssertJ |
| Integración (backend) | Endpoints críticos: auth, crear y borrar tweet, follow, like, timeline paginado sin duplicados, autorización sobre recursos ajenos | Spring Boot Test, Testcontainers (PostgreSQL), MockMvc |
| Integración (frontend) | Flujos principales exigidos: login, crear tweet y follow | Vitest, Testing Library, MSW |
| End-to-end | Al menos el flujo de auth completo: registro, login, ruta protegida y logout | Playwright contra el stack levantado |
| CI | Build, tests y reporte de cobertura en cada push | GitHub Actions |

**Seed:** un comando crea 10 o más usuarios con tweets, follows y likes cruzados, y es idempotente. Al terminar ya hay contenido en el timeline.

**README y Runbook (obligatorio, es lo primero que leen):** versiones exactas de prerequisitos (Java 21, Node 20, Docker), comandos de instalación en orden, cómo correr el seed, cómo levantar en modo desarrollo, cómo correr toda la suite de tests, variables de entorno con descripción y un `.env.example`, y credenciales de un usuario del seed. Además: justificación del stack y decisiones de arquitectura. La regla es probar el Runbook desde un clon limpio antes de entregar.

## Uso de IA en el flujo de trabajo

La IA acelera la ejecución; las decisiones de diseño, la revisión y los criterios de aceptación quedan en manos del ingeniero. El flujo es RFC → spec → implementación por incrementos, y cada incremento se revisa y se testea antes del siguiente.

| Etapa | Qué hace la IA | Qué decide y revisa el ingeniero |
| --- | --- | --- |
| RFC | Propone alternativas y detecta preguntas sin cubrir | Alcance, supuestos y decisiones finales |
| Spec | Redacta contratos y criterios de aceptación a partir del RFC | Valida contratos y casos borde |
| Implementación | Genera código por incrementos chicos, guiada por la spec | Revisa cada diff: seguridad, queries, nombres, capas |
| Tests | Genera los casos a partir de los criterios de aceptación | Verifica que los tests fallen cuando deben y que cubran el riesgo real |
| Documentación | Borradores de README y de la spec OpenAPI | Corrige y deja solo lo que aporta |

**Registro en `AI_WORKFLOW.md`:** herramientas usadas, qué se delegó y qué no, y ejemplos concretos del tipo "la IA propuso X, lo cambié por Y porque…". Ejemplos esperables: una paginación con OFFSET reemplazada por cursor, o un endpoint que permitía borrar tweets ajenos.

**Dónde no se delega:** manejo de passwords y tokens, autorización por recurso y el diseño del modelo de datos se escriben o revisan línea por línea.

**Formulario de entrega:** pide tres respuestas que no se pueden editar después de enviar: qué construiste, qué herramientas de IA usaste y para qué, y qué no hiciste y por qué. `AI_WORKFLOW.md` y la sección de fuera de alcance son la base para responderlas.

## Plan de ejecución y evolución

Las 72 horas se dividen en bloques verticales: cada uno termina funcionando, testeado y commiteado, así que si el tiempo se corta siempre hay algo entregable. El historial sigue lo que pide el enunciado: primero el scaffolding, después las features una por una con sus tests, y al final pulido, documentación y limpieza.

1. **Scaffolding (≈2 h):** monorepo `backend/` + `frontend/`, docker-compose, Flyway, CI, JaCoCo y `.env.example`. Primer commit.
2. **Auth (≈4 h):** registro, login, logout, refresh y rutas protegidas, con tests unitarios y de integración.
3. **Perfil y búsqueda (≈2 h):** username, bio, avatar placeholder y búsqueda por nombre o username.
4. **Tweets (≈2 h):** crear, borrar y listar por usuario, con paginación por cursor.
5. **Social y timeline (≈4 h):** follow, listas de seguidores y seguidos, likes con contador y timeline paginado.
6. **Frontend (≈8 h):** layout mobile-first, auth, timeline con scroll infinito, compositor, perfil y búsqueda, con los tests de integración de login, tweet y follow.
7. **Seed + E2E (≈2 h):** seed de 10+ usuarios y el E2E de auth con Playwright.
8. **Documentación y verificación (≈2 h):** README, Runbook, `AI_WORKFLOW.md` y prueba del Runbook desde un clon limpio.
9. **Bonus (con lo que sobre):** según la lista de la sección 6.

Eso suma unas 26 horas de trabajo dentro de las 72, con margen para imprevistos. Los commits son chicos, con Conventional Commits, y nunca se squashea.

**Evolución fuera del MVP:** timeline con fan-out on write en Redis para lecturas O(1); contadores desnormalizados; notificaciones por SSE o WebSockets; imágenes con storage S3 y URLs prefirmadas; rate limiting por usuario; y eventos (outbox + Kafka) para desacoplar el fan-out y las notificaciones.
