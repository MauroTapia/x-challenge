# 003-tweets — Decisiones

Decisiones que tomó el agente al especificar, planificar e implementar, sin grill previo: el ingeniero pidió avanzar sin
frenar y elegir siempre **la opción más simple que cumpla el contrato, la constitución y `docs/rfc.md`**. Todas están
pendientes de su revisión.

## Hechos de partida (no son decisiones)

- `tweets`, `likes` y sus índices ya existen en `V2026_12_14_1700__init_schema.sql`: `tweets_author_created_idx
  (author_id, created_at DESC, id DESC) WHERE deleted_at IS NULL` sirve tal cual para la paginación.
- `SecurityConfig` ya deja públicos `GET /tweets/*` y `GET /users/**`, y protege el resto. No se toca.
- La lista se apoya en `CursorCodec`, `CursorPage` y `PageLimit` de `shared/pagination`.
- El username se resuelve con `UserAccountService.findAccountByUsername` (`docs/orca-lanes.md`).

## Decisiones

### D1 — Sin migración
- **Decisión:** no se agrega ninguna; el esquema inicial ya tiene columnas, restricciones e índices.
- **Descartada:** índices o contadores nuevos. La regla IX pide contadores por query.

### D2 — Borrar dos veces
- **Decisión:** el autor que repite el `DELETE` recibe otra vez **204** y `deleted_at` no cambia (XII.5: `DELETE` es
  idempotente y repite el mismo status). Un id que nunca existió da **404**, como declara el contrato.
- **Descartada:** 404 en la segunda llamada, que cumple el contrato pero no XII.5.

### D3 — Tweet ajeno ya borrado
- **Decisión:** **404**. Para quien no es el autor, un tweet borrado no existe; un 403 revelaría que existió. El 403 queda
  para un tweet ajeno y visible.
- **Descartada:** 403 siempre que el autor sea otro.

### D4 — Qué es un carácter
- **Decisión:** se cuentan code points Unicode, igual que `maxLength` en OpenAPI y `char_length` en PostgreSQL. Así 280
  emojis simples entran. `@Size` cuenta unidades UTF-16 y los rechazaría, así que se usa `@Pattern`, cuyo motor recorre
  code points.
- **Descartada:** `@Size(max = 280)`. Contar grafemas (una familia de emojis = 1) tampoco: el contrato y la base no lo
  hacen.

### D5 — Espacios y contenido en blanco
- **Decisión:** se recorta con `strip()` y recién después se valida, como en el registro (001-auth, Q7): 280 caracteres más
  espacios alrededor es válido. Los saltos de línea internos se conservan.

### D6 — Caracteres que PostgreSQL no guarda
- **Decisión:** el carácter nulo (`\u0000`) y los surrogates sueltos dan **400** en `content`. Sin esto el primero
  termina en 500 y el segundo se guarda alterado o falla.

### D7 — 400 en el contrato (commit `feat(api)` propio)
- **Decisión:** se agrega `400` a `getUserTweets` (cursor o `limit` inválidos), `getTweet` y `deleteTweet` (id que no es un
  UUID). El servidor ya responde así (`CursorCodec`, `PageLimit`, `GlobalExceptionHandler`) y XII.8 exige que el status
  esté declarado.
- **Descartada:** ignorar el cursor inválido y devolver la primera página (esconde el error), o 404 para un id mal formado
  (obliga a un caso especial en el handler compartido).
- **Consecuencia:** `frontend/src/api/schema.d.ts` queda desactualizado. El pedido fue "nada de frontend", así que no se
  regenera acá; ver `review-notes.md`.
- `getFollowers` y `getFollowing` tienen el mismo hueco. Son de la lane 004-social y no se tocan.

### D8 — Lectura con SQL en la propia `infrastructure`
- **Decisión:** `TweetViewQueries` (`JdbcClient`) trae tweet, autor, `likeCount` y `likedByMe` en **una** consulta por
  página, con `SELECT` sobre `users` y `likes` (regla III, excepción de lectura). Las escrituras van por la entidad
  `Tweet` y Spring Data.
- **Descartada:** pedir el autor a `UserAccountService` y los likes a `social` por cada tweet (N+1 y ciclo de módulos).

### D9 — `TweetView` vive en `application`
- **Decisión:** el modelo de lectura es un record de `tweets.application`, que la consulta de `infrastructure` construye
  (mismo sentido que `JwtService` → `AuthProperties`). La API lo convierte en `TweetResponse`.
- **Descartada:** ponerlo en `infrastructure`: `api` no puede depender de esa capa.

### D10 — `createdAt` en microsegundos
- **Decisión:** se trunca al crear. PostgreSQL guarda microsegundos; sin truncar, el 201 y el `GET` siguiente podrían
  mostrar instantes distintos.

### D11 — Token válido de una cuenta que no existe
- **Decisión:** publicar con él da **401**. Hoy no se borran cuentas, pero sin el chequeo la clave foránea terminaría en
  500.

### D12 — `parentId` fuera de alcance
- **Decisión:** la entidad no mapea `parent_id` y la API no lo acepta ni lo expone; si llega en el body se ignora, como
  cualquier propiedad desconocida. Los hilos son bonus.

### D13 — Logs
- **Decisión:** INFO al crear y al borrar, solo con `tweetId` y `userId` (XI.6). Nunca el contenido.

### D14 — Cursor con una fecha imposible (archivo compartido, commit propio)
- **Decisión:** `CursorCodec.decode` acepta cualquier `Instant`, pero PostgreSQL no: un cursor fabricado con un año
  fuera de rango terminaría en 500. Se rechaza con 400 en el codec, para que todas las listas queden cubiertas. Commit
  `fix(shared)` aparte, porque `shared/pagination` no es de esta lane.
- **Descartada:** validarlo solo en tweets; las demás lanes heredarían el 500.

### D15 — Tests compartidos que suponían que no había endpoint de tweets
- **Decisión:** `SpringMvcErrorsIT` usaba `GET /tweets/{id}` como "ruta que no existe". Al existir la ruta, el test
  seguiría verde sin probar nada, así que pasa a una ruta que sí falta. `SecurityConfigIT` sigue valiendo (404 = pasó la
  seguridad) y solo cambia su comentario.
