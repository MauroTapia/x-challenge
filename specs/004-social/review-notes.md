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
