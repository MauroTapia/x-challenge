# 005-timeline-seed — Qué revisar

## Autorización

| Archivo | Qué mirar |
|---|---|
| `backend/src/main/java/com/xchallenge/timeline/application/TimelineService.java` | El lector sale solo del `Viewer` (la sesión). No hay ningún parámetro que elija de quién es el timeline. Anónimo → 401 |
| `backend/src/main/java/com/xchallenge/timeline/infrastructure/TimelineRepository.java` | `:reader` filtra `follows` y calcula `likedByMe`. Excluye `deleted_at`. Las dos variantes del SQL son constantes: ningún dato del request se concatena |
| `SecurityConfig` | **No cambió.** `/timeline` cae en `anyRequest().authenticated()` |

## Migraciones y modelo de datos

Ninguna migración. Alcanzan los índices que ya están (plan de la query en research.md, R7).

## Escrituras en tablas de otros módulos: el seed

| Archivo | Qué mirar |
|---|---|
| `scripts/seed.sql` | Escribe `users`, `tweets`, `follows` y `likes`. No es un módulo, así que la regla III se cumple, pero **`TableOwnershipTest` no mira esta carpeta**: validá que aceptás esa lectura (D1). Solo tiene `INSERT … ON CONFLICT DO NOTHING`, sin `UPDATE` ni `DELETE` |
| `scripts/seed.sql` | El hash BCrypt de `demo1234` está en el repo a propósito (D3) |
| `scripts/seed.sh` | Solo apunta al servicio `db` del compose, en una sola transacción |

## Fuera de la lane

| Archivo | Cambio |
|---|---|
| `shared/pagination/CursorCodec.java` (commit propio) | Un cursor con fecha fuera de 1970–9999 responde 400; antes la query fallaba y daba 500. Afecta a todas las listas (D5) |
| `auth/OptionalAuthIT.java` (test) | Esperaba 404 en `/timeline` porque la ruta no existía. Ahora exige 200 y valida el contrato |
| `README.md` | Solo la sección Seed |

## Pendiente o a saber

- Al mergear 003 y 004: si agregan columnas obligatorias a sus tablas, `SeedIT` falla y hay que actualizar
  `scripts/seed.sql`.
- Replies: el timeline no las filtra; se decide en el bonus de hilos (D4).
- Nada probado desde la UI: no hay frontend en este alcance.
- `scripts/seed.sh` se probó a mano (dos veces seguidas, antes de que existan las tablas, sin backend y con `db`
  caído). CI corre el SQL con `SeedIT`, pero no el script.
