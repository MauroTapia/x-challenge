# 001-auth — Decisiones del grill

Registro del `/grill-me` previo a `/speckit-specify` (2026-12-14). Cada decisión tiene la respuesta del
ingeniero y la alternativa descartada. Las aclaraciones del ingeniero que van más allá de la recomendación
están marcadas con **(ingeniero)**.

Alcance pedido: registro, login, refresh con rotación, logout y la entidad `User` mínima. Cubre los pendientes de
la constitución XI.5 (no loguear secretos) y XIII.4 (un solo refresh compartido ante un 401), y resuelve la auth
opcional en endpoints públicos (`followedByMe`, `likedByMe`).

## Hechos de partida (no son decisiones)

- Contrato: login por email y password; el registro abre sesión (201 + `AuthResponse` + cookie); cookie
  `refresh_token; HttpOnly; SameSite=Strict; Path=/api/v1/auth`.
- Front: el access token vive solo en memoria (`frontend/src/api/tokenStore.ts`).
- Constitución: BCrypt; refresh opaco guardado como SHA-256, rotado en cada uso y revocable; JWT de 15 min.
- `jjwt` 0.12.6 ya está en el `pom.xml`. `.env.example` define `JWT_SECRET`, `ACCESS_TOKEN_TTL=PT15M`,
  `REFRESH_TOKEN_TTL=P7D`.
- Lane `001-auth`: dueña de `auth/**`, `SecurityConfig`, `users/domain/User` y `UserRepository`.
- `refresh_tokens` (migración inicial) no tiene familia ni motivo de revocación.
- El perfil del front vive en `/u/:username`, así que ningún username choca con rutas del front: no hace
  falta lista de nombres reservados.

## Ronda 1

### Q1 — Detección de reuso del refresh token
- **Decisión:** al presentarse un token ya rotado se revoca toda la familia (todos los tokens del mismo login),
  se responde 401 y se loguea WARN con `userId` y `familyId`, nunca el token. Migración nueva que agrega
  `family_id UUID NOT NULL` a `refresh_tokens` (cambio de modelo de datos: revisión línea por línea).
- **(ingeniero)** La carrera entre pestañas se resuelve en el front: todo refresh, incluido el del arranque
  (Q13), corre dentro de `navigator.locks.request('auth-refresh')`. Una sola pestaña refresca a la vez y las
  demás usan la cookie ya rotada. Test que simula dos refresh concurrentes.
- **Descartada:** responder 401 sin revocar nada (un token robado seguiría sirviendo hasta que el legítimo
  rote).

### Q2 — Semántica de logout
- **Decisión:** logout se autentica con la cookie de refresh, sin bearer (`security: - refreshCookie: []`).
  Revoca la familia de la sesión, borra la cookie (`Max-Age=0`) y responde 204 siempre, aun sin cookie o con
  la cookie ya revocada (idempotente, regla XII). Sin 401 en logout. Cambio de contrato en commit
  `feat(api)` aparte.
- **Descartada:** mantener el bearer obligatorio (con el access token vencido no se podría cerrar sesión sin
  refrescar primero).

### Q3 — Auth opcional en rutas públicas
- **Decisión:** sin header → anónimo, con `followedByMe`/`likedByMe` en `false`. Bearer válido → ese usuario
  es el viewer. Bearer presente pero inválido o vencido → 401 también en rutas públicas, para que el
  cliente refresque y reintente. Las rutas públicas declaran `security: [{}, {bearerAuth: []}]` y el 401.
- **Descartada:** ignorar el token inválido y tratar al usuario como anónimo (vería flags incorrectos sin
  ningún aviso).

### Q4 — Cómo ven los otros módulos quién mira
- **Decisión:** tipo `Viewer` en `shared/web` (equivale a `Optional<UUID>`), resuelto por un
  `HandlerMethodArgumentResolver` que registra auth. Los controllers lo reciben como parámetro; los servicios
  reciben `Optional<UUID> viewerId`. Regla ArchUnit: fuera de `auth` nadie importa
  `org.springframework.security`.
- **Descartada:** que cada módulo lea el `SecurityContextHolder` (acopla todos los módulos a Spring Security).

### Q5 — Login fallido y enumeración
- **Decisión:** email inexistente y password incorrecta dan el mismo 401 con el mismo cuerpo
  (`"Invalid email or password"`). Con email inexistente igual se corre BCrypt contra un hash fijo para
  igualar tiempos. El 409 del registro se acepta como leak inevitable sin verificación de email.
- **Descartada:** errores distintos por caso (permite enumerar cuentas por mensaje o por tiempo).

### Q6 — Reglas de password
- **Decisión:** mínimo 8 caracteres y máximo 72 **bytes** en UTF-8 (BCrypt trunca en 72 bytes); si se pasa,
  400. Sin reglas de complejidad ni lista de passwords comunes.
- **Descartada:** validar solo 72 caracteres (una password no ASCII quedaría truncada sin aviso).

### Q7 — Normalización
- **Decisión:** email con `trim` y en minúsculas al guardar y al loguear. Username se guarda como lo escribió el
  usuario, único sin distinguir mayúsculas (índice `lower(username)`), y `GET /users/{username}` busca sin
  distinguir mayúsculas. `displayName` con `trim`; vacío → 400.
- **Descartada:** normalizar el username a minúsculas (pierde cómo quiere mostrarse el usuario).

### Q8 — JWT y secreto
- **Decisión:** HS256 con `JWT_SECRET`. Claims: `sub` (userId), `iat`, `exp`, `iss=x-challenge`; el username no
  va porque puede cambiar. Tolerancia de reloj de 30 s. El secreto se usa como string: la clave HMAC son sus
  bytes UTF-8, no se decodifica de base64. La app no arranca si esos bytes son menos de 32 (`AuthProperties`
  mide lo mismo que usa `JwtService`).
- **(ingeniero)** Sin chequeo de `change-me`: rompería `cp .env.example .env && docker compose up`.
  `.env.example` lleva un secreto de dev largo marcado como solo para dev, y el README explica cómo generar uno
  para producción.
- **Descartada:** rechazar el valor de ejemplo al arrancar (rompe el arranque desde un clon limpio).

### Q9 — Duración de la sesión
- **Decisión:** sesión deslizante: cada rotación entrega un refresh con 7 días desde ese momento. Sin tope
  absoluto. Varias sesiones simultáneas permitidas (una por login); logout cierra solo la actual. Sin limpieza
  de tokens vencidos en el MVP.
- **(ingeniero)** La sesión deslizante sin tope se documenta como riesgo conocido.
- **Descartada:** tope absoluto de 30 días desde el login (una columna más, no hace falta para el challenge).

### Q10 — Atributo `Secure` de la cookie
- **Decisión:** `Secure` por defecto, configurable con `COOKIE_SECURE`; `Max-Age` igual a `REFRESH_TOKEN_TTL`.
  Se actualiza la descripción de `RefreshCookie` en el contrato.
- **(ingeniero)** Configurable porque Safari puede no aceptar `Secure` en `http://localhost`. El ingeniero lo
  prueba en Safari antes de cerrarlo.
- **Descartada:** `Secure` siempre sin flag (podría romper Safari en local).
- **Corrección (ingeniero, 2026-12-16):** el problema se confirmó con WebKit, el motor de Safari: en
  `http://localhost` descarta la cookie `Secure` y la sesión se pierde en cada recarga. `.env.example` y
  `docker-compose.yml` pasan a `COOKIE_SECURE=false`, porque el stack local es HTTP; `application.yml` mantiene
  `true` por defecto y en producción, con HTTPS, va `true`. Playwright suma un proyecto `webkit` y
  `e2e/session.spec.ts` (registro, recarga, la sesión sigue): con `COOKIE_SECURE=true` falla solo en `webkit`.
  El ingeniero lo probó después en Safari real y funciona (T036 de 007).

### Q11 — Rate limiting y bloqueo por intentos
- **Decisión:** fuera del MVP; documentado como riesgo conocido en el RFC y el README.
- **Descartada:** implementarlo ahora (costo alto para 72 h).

### Q12 — Test XI.5 (no loguear secretos)
- **Decisión:** test de integración con `OutputCaptureExtension` y los loggers `org.springframework.web`,
  `org.springframework.security` y `com.xchallenge` en DEBUG. Recorre registro, login, refresh y logout, y
  verifica que la salida no contenga la password, el access token, el refresh token en crudo, el valor de
  `Authorization` ni el de `Cookie`/`Set-Cookie` (Q21 suma el email).
- **Descartada:** correrlo en INFO (no probaría nada: en INFO casi nada se loguea).

### Q13 — Refresh al arrancar
- **Decisión:** al arrancar, el front llama `POST /auth/refresh` (dentro del lock de Q1). 200 → hay sesión;
  401 → anónimo. Mientras tanto las rutas protegidas muestran un loader en vez de redirigir a `/login`.
- **Descartada:** guardar el access token en `localStorage` para sobrevivir al reload (expuesto a XSS).

## Ronda 2

### Q14 — Rotación atómica y respuesta perdida
- **Decisión:** la rotación es un `UPDATE` condicional que solo sigue si afectó exactamente 1 fila; dos
  refresh simultáneos con el mismo token dan uno 200 y el otro 401 por reuso. IT concurrente de backend. Si
  la respuesta se pierde en la red, el siguiente refresh es reuso y el usuario vuelve a loguearse: se
  documenta como riesgo conocido.
- **(ingeniero)** Tres casos distinguibles, un test por caso:
  - token inexistente → 401;
  - token vencido → 401, con `expires_at > now()` en el `WHERE` para no rotar vencidos;
  - token ya revocado → reuso: se revoca la familia y se loguea WARN (refinado en Q23).
- **Descartada:** período de gracia en el que el token viejo devuelve el mismo token nuevo (obliga a guardar el
  token nuevo cifrado, porque hoy solo se guarda el hash).

### Q15 — Fallback sin `navigator.locks`
- **Decisión:** si `navigator.locks` no existe (contexto no seguro, por ejemplo Docker por IP de LAN), el
  refresh usa single-flight dentro de la pestaña (promesa compartida) y emite un `console.warn` una vez.
- **(ingeniero)** El README aclara que el acceso por IP de LAN requiere `COOKIE_SECURE=false`.
- **Descartada:** exigir `navigator.locks` y fallar sin él.

### Q16 — Reglas del interceptor (XIII.4)
- **Decisión:**
  - solo intercepta un 401 de una request que llevaba bearer y cuya ruta no es `/auth/*`;
  - clona la request antes de enviarla para poder reenviar el body;
  - los 401 concurrentes comparten la misma promesa de refresh, que corre dentro del lock;
  - reenvía la request original una sola vez con el token nuevo; si el reenvío da 401 no hay segundo
    refresh: se limpia la sesión.
- **Descartada:** refrescar ante cualquier 401 (incluido el anónimo o el del propio refresh: bucles).

### Q17 — Falla del refresh
- **Decisión:** 401 → se limpia el token, el estado pasa a anónimo y se redirige a `/login?next=<ruta>`. Error
  de red o 5xx → no se limpia la sesión; la request original falla con su error y se muestra el `requestId`,
  sin redirigir.
- **(ingeniero)** `next` se valida: solo rutas internas que empiezan con `/` y no con `//`; si no, `/`. Test
  unitario, porque es un open redirect.
- **(ingeniero)** También al arrancar: si el refresh inicial falla por red o 5xx, `AuthProvider` no pasa a
  anónimo (la cookie puede seguir siendo válida) sino a un estado de error con el mensaje, su `requestId` y un
  botón "Reintentar".
- **Descartada:** desloguear ante cualquier falla del refresh (una caída momentánea desloguearía a todos).

### Q18 — Logout con otras pestañas abiertas
- **Decisión:** el logout se avisa por `BroadcastChannel('auth')` y las demás pestañas limpian su sesión al
  instante. Login y refresh no se difunden.
- **Descartada:** aceptar la ventana de hasta 15 minutos en la que las otras pestañas siguen con su access token.

### Q19 — Usuario en `AuthResponse`
- **Decisión:** `AuthResponse.user` pasa de `UserProfile` a `UserSummary` (id, username, displayName). El
  perfil completo sale de `getMe` (lane 002). Commit `feat(api)` aparte.
- **Descartada:** llenar `UserProfile` desde auth (leer tablas de 002, 003 y 004 o duplicar sus queries).

### Q20 — Alcance de 001 en el frontend
- **Decisión:** 001 entrega el backend y la parte de auth del front en `src/api` y `src/auth`: interceptor con
  lock, refresh al arrancar, `AuthProvider`, `BroadcastChannel`, `ProtectedRoute` con loader y `X-Request-Id`
  en cada request (XI.7). Los formularios de login y registro quedan en la lane `frontend-shell`.
  Consecuencia sin decisión: `SecurityConfig` agrega `X-Request-Id` a los headers permitidos y expuestos por
  CORS.
- **Descartada:** que 001 incluya también las pantallas (choca con la lane `frontend-shell`).

### Q21 — Logs de eventos de negocio
- **Decisión:** INFO `user registered userId=…`, `login succeeded userId=…`, `logout userId=…`; INFO
  `login failed` sin ningún identificador; WARN `refresh token reuse detected userId=… familyId=…`. Nunca se
  loguean email, password ni tokens; el test de XI.5 también verifica el email.
- **Descartada:** loguear el email en login fallido (PII y ayuda a enumerar).

### Q22 — Cuerpo del 409 en registro
- **Decisión:** Problem con `errors: [{field: "email" | "username", message: "already taken"}]`; si ambos están
  tomados se reportan ambos. Una carrera entre registros se resuelve con el índice único: se captura la
  violación por nombre de constraint y devuelve el mismo 409.
- **(ingeniero)** El 409 con `errors[]` se documenta en el contrato, en el mismo commit `feat(api)` que Q19.
- **Descartada:** 409 genérico sin campo (el formulario no sabría qué marcar).

## Ronda 3

### Q23 — Revocado por rotación vs. revocado por logout
- **Decisión:** la misma migración de `family_id` agrega `revoked_reason VARCHAR(16)` con CHECK
  `IN ('ROTATED', 'LOGOUT', 'REUSE')`. Al refrescar:
  - inexistente → 401;
  - vencido → 401;
  - revocado con `ROTATED` → reuso: se revoca la familia con `REUSE`, WARN, 401;
  - revocado con `LOGOUT` o `REUSE` → 401 silencioso, sin WARN.
- **(ingeniero)** La migración agrega también `CHECK ((revoked_at IS NULL) = (revoked_reason IS NULL))`.
- **(ingeniero)** En el front, logout también corre dentro de `navigator.locks.request('auth-refresh')`, para no
  cruzarse con un refresh en vuelo.
- **(ingeniero)** Test de backend para el caso del logout: 401 sin WARN.
- **Descartada:** tratar cualquier token revocado como reuso (WARN falsos y revocaciones redundantes después de
  cada logout).

### Q24 — Cookie borrada en todo 401 de refresh y un solo WARN por robo (ingeniero, Fase 6)
- **Decisión:**
  - todo 401 de `POST /auth/refresh` borra la cookie (`Set-Cookie` con `Max-Age=0`, header
    `RefreshCookieCleared` declarado en el contrato con un commit `feat(api)` aparte): un token rechazado no
    vuelve a servir nunca, así que el navegador no tiene por qué seguir mandándolo;
  - el WARN `refresh token reuse detected` se loguea solo si `revokeActiveInFamily` revocó al menos un token.
    Si un atacante presenta dos veces el mismo token robado, la segunda vez no queda nada activo en la familia
    y no hay alarma nueva: un robo es un WARN, no uno por intento.
- **Tests:** `AuthRefreshIT` y `AuthRefreshReuseIT` exigen la cookie borrada en cada 401;
  `AuthRefreshReuseIT.should_warn_once_when_the_same_stolen_token_is_presented_twice`.
- **Descartada:** loguear WARN en cada presentación de un token rotado (el mismo robo dispararía alertas
  repetidas y ruidosas).

## Hallazgos de implementación

### H1 — Búsquedas sin distinguir mayúsculas: `lower()` y no `upper()` (T008)
- **Hallazgo:** las queries derivadas de Spring Data con `IgnoreCase` (`existsByEmailIgnoreCase`, …) generan
  `upper(email) = upper(?)`. Los índices únicos del esquema inicial son sobre `lower(email)` y `lower(username)`
  (`users_email_lower_uk`, `users_username_lower_uk`), así que Postgres no los usaría y haría un seq scan.
- **Decisión:** `UserRepository` mantiene los nombres de los métodos pero los declara con `@Query` y
  `lower(x) = lower(:x)`, para que coincidan con las expresiones de los índices.
- Lo propuso el agente en el 🔍 de esquema y entidades y lo aprobó el ingeniero; queda anotado para que 002 siga la
  misma convención.
- **Descartada:** índices nuevos sobre `upper(...)` (duplica índices y obliga a una migración más).

### H2 — Solo HS256 al verificar el access token (T016)
- **Hallazgo:** `Jwts.parser().verifyWith(key)` acepta cualquier algoritmo HMAC que la longitud de la clave
  permita. Con un secreto de 48 bytes o más (el de `.env.example` lo es) un token HS384 firmado con la misma clave
  también verificaba, aunque R3 fija HS256.
- **Decisión:** `JwtService.verify` rechaza todo `alg` distinto de `HS256`.
- **Prueba:** `JwtServiceTest.should_reject_a_token_signed_with_another_hmac_algorithm`. Mutante: con el chequeo
  reemplazado por `if (false)` ese test falla; con el chequeo pasa.
- Lo propuso el agente en el 🔍 de T016 y lo aprobó el ingeniero.

### H3 — Token sin `sub` daba 500 (T016)
- **Hallazgo:** un token bien firmado pero sin `sub` llegaba a `UUID.fromString(null)` y lanzaba
  `NullPointerException`, que no captura el `catch` de `JwtException`/`IllegalArgumentException`: el filtro de
  T056 lo habría convertido en un 500 en vez de un 401.
- **Decisión:** `verify` devuelve vacío cuando falta `sub`.
- **Prueba:** `JwtServiceTest.should_reject_a_token_without_subject`, visto en rojo (NPE) antes del arreglo.
- Lo encontró el agente en el 🔍 de T016 y lo aprobó el ingeniero. `verify` sigue devolviendo `Optional<UUID>`:
  el 401 no distingue entre vencido e inválido (ingeniero).

### H4 — El interceptor podía reenviar un request como otro usuario (bug latente, 2026-12-16)
- **Hallazgo:** detectado en el plan de 007-frontend-shell. Tras un 401, el reenvío usa el token vigente sin verificar
  que sea del mismo usuario. No era alcanzable sin pantallas para cambiar de usuario.
- **Decisión:** se corrige en 007 (T006). Detalle en [007, H1](../007-frontend-shell/decisions.md).

## Riesgos conocidos aceptados

- Sesión deslizante sin tope absoluto (Q9).
- Respuesta de refresh perdida en la red → reuso → re-login (Q14).
- Sin rate limiting ni bloqueo por intentos fallidos (Q11).
- El 409 del registro revela si un email o username existe (Q5, Q22).

## Cambios de contrato que salen de acá (commits `feat(api)` aparte)

1. Logout con `refreshCookie`, 204 siempre, sin 401 (Q2).
2. Rutas públicas con `security: [{}, {bearerAuth: []}]` y 401 (Q3).
3. `RefreshCookie` con `Secure` y `Max-Age` (Q10).
4. `AuthResponse.user` → `UserSummary` y 409 con `errors[]` en registro (Q19, Q22).
