# 002-profile-search — Decisiones

Sin grill ni `/speckit-clarify`: el ingeniero pidió elegir, ante cada duda, la opción más simple que cumpla el contrato,
la constitución y `docs/rfc.md`, y anotarla acá (2026-12-16). Lo que hay que revisar línea por línea está en
[review-notes.md](./review-notes.md).

| # | Duda | Decisión | Descartado |
|---|---|---|---|
| D1 | Orden de la búsqueda (el contrato no lo fija) | Cuenta más nueva primero, `(created_at, id)` descendente: es el cursor que exige la regla VI y ya existe en `shared/pagination` | Orden por relevancia: otro cursor y más SQL |
| D2 | Índice para ese orden | Migración nueva con `users (created_at DESC, id DESC)`: la regla VI pide keyset sobre un índice, y los trigramas no sirven para textos de 1 o 2 letras | Ordenar sin índice |
| D3 | `%`, `_` y `\` en `q` | Se escapan: se buscan literalmente (`_` es válido en un username) | Dejar que actúen como comodines |
| D4 | `q` en blanco (`" "`), que el contrato no prohíbe | 400 con `errors[q]`; a `q` se le quitan los espacios de los bordes | Devolver todos los usuarios |
| D5 | `PATCH {}` | 400 (`minProperties: 1` en el contrato) | 200 sin cambios |
| D6 | Campo `null` en el PATCH | Vale como no enviado. `{"bio": null}` solo → 400 por D5. Para borrar la bio se manda `""` | Distinguir `null` de ausente: pide un tipo especial en el DTO |
| D7 | Espacios en `displayName` y `bio` | Se quitan los de los bordes, como en el registro (Q7 de 001-auth); un nombre en blanco es 400 | Guardar tal cual |
| D8 | Cómo se cuentan 50, 160 y 50 caracteres | Por carácter Unicode, como el contrato y `VARCHAR`; `@Size` cuenta un emoji como 2. Se usa `@Pattern`, que además rechaza el carácter NUL, que PostgreSQL no puede guardar (sería un 500) | `@Size` |
| D9 | Token válido de una cuenta que ya no existe en `/users/me` | 401: el contrato solo declara 200, 400 y 401, y volver a iniciar sesión es lo que corresponde | 404 (no está en el contrato) |
| D10 | La regla IV pide un test de 403 al editar un perfil | No hay 403 posible: la ruta es `/users/me` y el id sale del token, así que no se puede nombrar un perfil ajeno. Se prueba que un PATCH no toca a otro usuario, aunque el body mande un `id` o `username` | Agregar un 403 inalcanzable al contrato |
| D11 | Qué cuenta `tweetsCount` | Todos los tweets no borrados, también las respuestas (para el RFC una respuesta es un tweet) | Excluir respuestas (son bonus) |
| D12 | Username con formato imposible en `GET /users/{username}` | 404: el contrato no declara 400 en esa operación | Validar el formato |
| D13 | El validador de contrato rechazaba toda respuesta `UserProfile` (cada rama del `allOf` veía como sobrantes los campos de la otra) | `withResolveCombinators(true)` en `ContractValidator`, en un commit aparte; hay tests de que sigue rechazando campos de más y de menos | Ignorar `additionalProperties` (dejaría pasar un `email` filtrado) o reescribir el esquema sin `allOf` |

**D10 — Decisión del ingeniero (2026-12-16):** con `/users/me` el 403 es imposible por construcción, porque el endpoint solo
opera sobre el usuario del token. La regla IV se cumple por diseño y lo prueba el test de que `PATCH /users/me` ignora
cualquier id del cliente (`OwnProfileIT.should_never_change_another_user_even_if_the_body_names_one`).
