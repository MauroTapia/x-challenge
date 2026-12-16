# 004-social — Para revisar línea por línea

Autorización y migraciones escritas por el agente con permiso del ingeniero (2026-12-16). `BE/` es
`backend/src/main/java/com/xchallenge/` y `BT/` es `backend/src/test/java/com/xchallenge/`.

## Autorización

### A1 — Follow y unfollow
- **Archivos:** `BE/social/api/FollowController.java` (`follow`, `unfollow`, `requireUser`) y
  `BE/social/application/FollowService.java`.
- **Qué mirar:**
  - el seguidor sale solo de `Viewer`; el path aporta únicamente a quién se sigue;
  - `requireUser` da 401 con un viewer anónimo, aunque `SecurityConfig` ya lo corte antes;
  - el orden de los argumentos en `insertIfAbsent(followerId, followeeId)` y en `new FollowId(...)`: invertidos, uno
    haría que otro lo siga;
  - "seguirse a uno mismo" compara ids, no usernames.
- **Tests:** `FollowIT` (401, 400, 404, dirección del follow) y `FollowControllerTest`.
- `SecurityConfig` **no cambió**: `POST` y `DELETE` caen en `anyRequest().authenticated()`.

### A2 — Like y unlike
- **Archivos:** `BE/social/api/LikeController.java` (`like`, `unlike`, `requireUser`),
  `BE/social/application/LikeService.java` y `existsTweet` en `BE/social/infrastructure/LikeRepository.java`.
- **Qué mirar:**
  - quien da like sale solo de `Viewer`;
  - `existsTweet` filtra `deleted_at is null`: un tweet borrado responde 404 también en `DELETE`;
  - no hace falta ser el autor, ni hay regla contra el like propio (D5);
  - los dos argumentos de `insertIfAbsent` son `UUID`: verificar que estén en el orden (usuario, tweet).
- **Tests:** `LikeIT` (401, 404, likes ajenos intactos) y `LikeControllerTest`.

### A3 — Listas públicas
- **Archivos:** `BE/social/api/FollowController.java` (`followers`, `following`) y las cuatro consultas de
  `BE/social/infrastructure/FollowRepository.java`.
- **Qué mirar:** son públicas por el contrato, así que importa qué exponen: el `SELECT` trae solo id, username y
  display_name, nunca el email. Cada consulta filtra por el lado correcto: seguidores por `followee_id`, seguidos por
  `follower_id`.
- **Tests:** `FollowListIT`.

## Migraciones

### M1 — `backend/src/main/resources/db/migration/V2026_12_16_0845__follows_keyset_indexes.sql`
- **Qué hace:** crea un índice por lista con el orden exacto del cursor y borra `follows_followee_idx`, que el primero
  reemplaza. No toca columnas, claves ni restricciones (D7).
- **Qué mirar:**
  - que nadie dependa del índice borrado: el nuevo empieza con las mismas dos columnas, así que sirve para lo mismo
    (por ejemplo, contar seguidores en 002);
  - el orden de merge: si otra lane mergea antes una migración con versión posterior a `2026_12_16_0845`, Flyway
    rechaza esta en las bases que ya aplicaron la otra. Una base nueva no tiene problema. Antes del merge, renombrarla si
    hace falta.
- **Tests:** `FollowSchemaIT`.

## Mutantes a mano (T018)

Cada cambio se aplicó solo, se corrió el IT correspondiente y se revirtió. Los 7 hicieron fallar al menos un test.

| Mutante | Lo detecta |
|---|---|
| `insertIfAbsent` de follow sin `on conflict do nothing` | `FollowIT`, 2 tests |
| `insertIfAbsent` de like sin `on conflict do nothing` | `LikeIT`, 2 tests |
| `existsTweet` sin `deleted_at is null` | `LikeIT`, 1 test |
| Cursor solo por fecha, sin desempate por id | `FollowListIT`, 1 test en las dos listas |
| Cursor con `<=` en vez de `<` | `FollowListIT`, 3 tests |
| Follow con seguidor y seguido invertidos | `FollowIT`, 3 tests |
| Unfollow con seguidor y seguido invertidos | `FollowIT`, 2 tests |
