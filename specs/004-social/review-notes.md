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
