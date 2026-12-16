# 004-social — Decisiones

El ingeniero pidió (2026-12-16) no frenar: ante una decisión, la opción más simple que cumpla el contrato, la
constitución y `docs/rfc.md`, anotada acá. Las tomó el agente; **todas quedan para revisar**.

### D1 — Dónde viven los datos: Spring Data con entidades mínimas
- **Decisión:** `FollowRepository` y `LikeRepository` son interfaces Spring Data en `social/infrastructure` sobre las
  entidades `Follow` y `Like` (clave compuesta con `@EmbeddedId`). Las lecturas de `users` y `tweets` son consultas
  nativas `SELECT` ahí mismo. Lo pide la regla X.1 ("repositories are Spring Data interfaces").
- **Descartada:** `JdbcClient` sin entidades. Ahorra cuatro clases chicas, pero se aparta de X.1.

### D2 — El contrato no declaraba el 400 en cuatro operaciones
- **Problema:** `getFollowers` y `getFollowing` aceptan `cursor` y `limit` pero solo declaraban 401 y 404; `like` y
  `unlike` reciben un UUID y tampoco declaraban el 400 que ya devuelve `GlobalExceptionHandler` si el id no lo es. La
  regla XII.8 prohíbe responder un status no declarado.
- **Decisión:** agregar `'400': ValidationError` a esas cuatro operaciones, en un commit `feat(api)` aparte y anterior
  al código. Es aditivo.
- **Consecuencia:** `frontend/src/api/schema.d.ts` se genera del contrato y queda desactualizado. No se regeneró porque
  el alcance es "nada de frontend": hasta correr `npm run gen:api`, el paso `check:api` del CI falla.
- **Descartadas:** ignorar un `limit` o un cursor inválido (esconde errores del cliente y contradice `PageLimit`);
  responder 404 a un id que no es UUID (código extra para no tocar dos líneas del contrato).
- **Para la lane 003:** a `getUserTweets` le falta el mismo 400, y a `getTweet` y `deleteTweet` el del id. No se
  tocaron por ser de otra lane.

### D3 — Seguirse a uno mismo
- **Decisión:** `POST` → 400 (regla VII). Se comparan ids, no usernames, así que `ADA` también es Ada. `DELETE` → 204: el
  contrato no declara 400 ahí y nunca hay nada que borrar. Un usuario inexistente da 404 en los dos.

### D4 — Buscar al usuario
- **Decisión:** `UserAccountService.findAccountByUsername`, como fija `docs/orca-lanes.md`. Un username con formato
  imposible no existe: 404, sin validación aparte.

### D5 — Like a un tweet propio
- **Decisión:** permitido. El contrato y el RFC no lo prohíben.

### D6 — Qué no expone este módulo
- **Decisión:** sin contadores ni `followedByMe`/`likedByMe`: cada lane los lee con SQL (`docs/orca-lanes.md`).
  `UserPage` trae `UserSummary`, que no tiene marcas del viewer; por eso las listas no reciben `Viewer`. Un bearer
  inválido sigue dando 401 porque lo corta el filtro de auth.

### D7 — Índices para las listas (migración)
- **Decisión:** el índice `follows_followee_idx` no incluye el desempate y la lista de seguidos no tiene índice con
  fecha. Migración nueva con `(followee_id, created_at DESC, follower_id DESC)`, que reemplaza al anterior, y
  `(follower_id, created_at DESC, followee_id DESC)`. La regla VI pide keyset "over an index". No cambian columnas,
  claves ni restricciones.

### D8 — Cursor de las listas
- **Decisión:** `Cursor(createdAt, id)` de `shared`, con la fecha del follow y el id del usuario **listado**. El par es
  único en cada lista, porque el otro lado del follow está fijo. La primera página y las siguientes son consultas
  distintas, para no tipar parámetros nulos.

### D9 — Like de un tweet que se borra en el mismo instante
- **Decisión:** sin lock. Si el borrado entra entre el chequeo y el `INSERT`, queda un like sobre un tweet borrado, que
  nadie muestra ni cuenta (borrado lógico). Es lo mismo que haber dado like un instante antes.

### D10 — Token válido de una cuenta que ya no existe
- **Decisión:** no se trata. El MVP no borra cuentas, así que no puede pasar; si pasara, la FK lo frena y da 500.

### D11 — Cursor manipulado con una fecha imposible (hallazgo de `/speckit-analyze`)
- **Problema:** `CursorCodec` acepta cualquier `Instant`, también años que `timestamptz` no puede guardar. Un cursor
  fabricado llega a la consulta y rompe ahí, con un 500 en vez de un 400.
- **Decisión:** `CursorCodec` rechaza fechas fuera de los años 1970–9999. Es de `shared`: commit `fix(shared)` aparte.
  Sirve a todas las listas.
- **Descartada:** validarlo en `social` (las lanes 002, 003 y 005 tendrían el mismo error).
