# 002-profile-search — Para revisar línea por línea

Autorización y migraciones que escribió el agente con permiso previo del ingeniero (2026-12-16).

## Autorización

### Regla IV y el 403 al editar un perfil (D10)
- **Qué mirar**: la constitución pide un test de 403 para "edit profile". Con `PATCH /users/me` no existe ese caso, y el
  contrato no declara 403. En su lugar, `OwnProfileIT` prueba que editar no toca a otro usuario. Cerrado por el
  ingeniero: la regla se cumple por diseño (D10).

### `followedByMe` y lo que se expone en un perfil — `users/infrastructure/UserQueries.java`
- **Qué mirar**: el sentido del `EXISTS` (`follower_id` = quien mira, `followee_id` = el perfil) y que el `SELECT` no
  trae `email` ni `password_hash`. `SecurityConfig` no cambió: ya dejaba pública `GET /users/**` y protegía `/users/me`.

### De quién es el perfil que se lee y se edita — `users/api/UserController.java`, `users/application/UserProfileService.java`
- **Qué mirar**: en `getMe` y `updateMe` el id sale solo de `viewer.userId()` (el token). Un `id`, `username` o `email` en
  el body se ignora. Sin identidad, o con una cuenta borrada, es 401 (D9).

### El UPDATE del perfil — `users/infrastructure/UserRepository.java`, `updateProfile`
- **Qué mirar**: filtra por `id` y solo toca `display_name` y `bio`. Es la única escritura nueva sobre `users`.
- `users/api/UpdateProfileRequest.java`: límites y recorte de espacios (D7, D8).

## Migraciones

### `backend/src/main/resources/db/migration/V2026_12_16_0900__users_created_at_index.sql`
- **Qué mirar**: solo crea `users_created_idx` en `users (created_at DESC, id DESC)` (D2). No toca datos ni columnas, ni
  suma una tabla a `TableOwnershipTest`.
- **Orden entre lanes**: si otra lane mergea después una migración con timestamp menor a `2026_12_16_0900`, Flyway la
  rechaza en una base que ya aplicó esta. Una base nueva (tests, clon limpio) no tiene ese problema.

## Fuera de la lane `users/**` (commits propios)

- `shared/pagination/CursorCodec.java`: un cursor con fecha fuera de los años 1–9999 ahora es 400 (antes, 500). Sirve a
  todas las listas.
- `support/ContractValidator.java` (tests): fusiona los `allOf` (D13).
- `SecurityConfig`, `GlobalExceptionHandler` y `contracts/openapi.yaml`: sin cambios.

## Encontrado y no tocado (lane auth)

- `POST /auth/register` con un carácter NUL en `displayName` responde 500, y con 50 emojis responde 400 aunque el contrato
  los permite (`@Size` cuenta cada uno como 2). Comprobado con un test temporal. Se arregla en `RegisterRequest` con el
  mismo `@Pattern` de `UpdateProfileRequest`.
