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

## Fuera de la lane (commits propios)

| Archivo | Qué mirar |
|---|---|
| `contracts/openapi.yaml` (`feat(api)`) | `400` en `getUserTweets`, `getTweet` y `deleteTweet`. Solo agrega (D7) |
| `shared/pagination/CursorCodec.java` (`fix(shared)`) | Rechaza cursores con fecha fuera de 1970–9999. Afecta a todas las listas (D14) |
| `SpringMvcErrorsIT`, `SecurityConfigIT` (`test(shared)`) | El primero cambia de ruta para seguir probando una inexistente; el segundo, solo el comentario (D15) |

**Pendiente tuyo:** `frontend/src/api/schema.d.ts` quedó desactualizado por el cambio de contrato. No se tocó porque el
pedido fue "nada de frontend". En el PR, el paso de CI `npm run check:api` va a fallar hasta correr `npm run gen:api` en
`frontend/` y commitear el resultado.

## Cómo se verificó que los tests prueban algo

Además de verlos en rojo antes de implementar, 11 mutantes a mano; todos hicieron fallar al menos un test: sin chequeo de
autor, 403 para un ajeno ya borrado, sin filtro `deleted_at`, keyset solo por fecha, keyset con `<=`, `likedByMe` de
cualquiera, lista sin filtro de autor, segundo borrado que pisa la fecha, sin truncar a microsegundos, largo 281 y sin
control de caracteres no guardables.

Plan de la lista sobre 100.000 tweets y 200.000 likes: `Index Scan using tweets_author_created_idx` con la condición del
cursor dentro del índice; lee 21 filas para una página de 20, sin `Sort`. Los likes usan `likes_tweet_idx` y `likes_pkey`.
