# 002-profile-search — Para revisar línea por línea

Autorización y migraciones que escribió el agente con permiso previo del ingeniero (2026-12-16).

## Autorización

### Regla IV y el 403 al editar un perfil (D10)
- **Qué mirar**: la constitución pide un test de 403 para "edit profile". Con `PATCH /users/me` no existe ese caso, y el
  contrato no declara 403. En su lugar, `OwnProfileIT` prueba que editar no toca a otro usuario. Si preferís que la regla
  lo diga, es una enmienda tuya.

### `followedByMe` y lo que se expone en un perfil — `users/infrastructure/UserQueries.java`
- **Qué mirar**: el sentido del `EXISTS` (`follower_id` = quien mira, `followee_id` = el perfil) y que el `SELECT` no
  trae `email` ni `password_hash`. `SecurityConfig` no cambió: ya dejaba pública `GET /users/**` y protegía `/users/me`.
