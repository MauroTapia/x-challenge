# 003-tweets — Notas para la revisión línea por línea

Autorización y migraciones (constitución IV) escritas sin frenar, con autorización del ingeniero. Todo está pendiente de
su revisión.

## Migraciones

**Ninguna.** El esquema inicial alcanza (D1). Nada que revisar en `db/migration`.

## Autorización

| # | Archivo | Qué mirar |
|---|---|---|
| A1 | `backend/src/main/java/com/xchallenge/tweets/application/TweetCommandService.java`, `delete` | Única regla por recurso de la feature. El autor se compara con el id del token, nunca con algo del request. Orden: no existe → 404; ajeno y ya borrado → 404 (D3); ajeno y visible → 403; propio → borra, o no cambia nada si ya estaba borrado (D2). Las dos respuestas 404 son idénticas |
| A2 | `backend/src/main/java/com/xchallenge/tweets/api/TweetController.java`, `signedIn` | `POST` y `DELETE` toman el usuario de `Viewer`. Si fuera anónimo responden 401; hoy `SecurityConfig` lo corta antes, así que es una segunda barrera sin test propio |
| A3 | `backend/src/main/java/com/xchallenge/tweets/application/TweetCommandService.java`, `create` | El autor es el usuario del token. Si su cuenta no existe, 401 (D11). El body no puede elegir autor |
| A4 | `backend/src/main/java/com/xchallenge/tweets/infrastructure/TweetViewQueries.java`, `SELECT_VISIBLE` | Toda lectura parte de acá: `deleted_at is null` oculta los borrados, también a su autor. Solo hay `SELECT` sobre `users` y `likes`, y de `users` salen id, username y nombre, nunca email ni hash |
| A5 | `SecurityConfig` | **No se tocó.** Ya dejaba públicos `GET /tweets/*` y `GET /users/**` y protegía `POST` y `DELETE` |
