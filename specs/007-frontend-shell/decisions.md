# 007-frontend-shell — Decisiones del grill

Registro del `/grill-me` previo a `/speckit-specify` (2026-12-16). Cada decisión tiene la respuesta del
ingeniero y la alternativa descartada. Lo que el ingeniero agregó o corrigió sobre la recomendación de la IA está
marcado con **(ingeniero)**. Las referencias "Qn de 001" apuntan a
[001-auth/decisions.md](../001-auth/decisions.md).

Alcance pedido: pantallas de login y registro, layout con navegación y logout, sobre la capa de sesión de
001-auth (`useAuth`, `session.accept`, `safeNext`, `formatApiError`).

## Hechos de partida (no son decisiones)

- `package.json` no tiene librería de formularios ni de validación.
- El contrato hace públicos el perfil, la búsqueda y el tweet (Q3 de 001); `App.tsx` hoy exige sesión para todo
  salvo `/login` y `/register`.
- El registro abre sesión: 201 con `AuthResponse` y cookie, sin login aparte.
- La UI está en castellano; varios textos del backend están en inglés.
- El caché de TanStack Query no se limpia al cerrar sesión.
- Todo 401 de refresh borra la cookie (Q24 de 001).
- Con el backend caído, nginx puede tardar unos 30 s en responder 504 (visto en la prueba de 001).

## Ronda 1

### Q1 — Alcance
- **Decisión:** login, registro, layout, navegación, menú de usuario con logout y página 404. Inicio, Buscar y
  Perfil siguen como placeholders para `frontend-features`.
- **Descartada:** "olvidé mi contraseña" y "recordarme" (el backend no los soporta).

### Q2 — Número de spec
- **Decisión:** `007-frontend-shell`. Los números 002 a 006 ya están asignados en `docs/orca-lanes.md`, aunque
  esta feature se implemente antes.

### Q3 — Rutas públicas
- **Decisión:** `/u/:username` y `/search` se ven sin sesión, como permiten el contrato y Q3 de 001. Solo Inicio la
  exige. El visitante ve el mismo layout con "Iniciar sesión" y "Crear cuenta" en lugar del menú de usuario.
- **Descartada:** exigir sesión en toda la app (contradice el contrato).

### Q4 — Carrera entre login y refresh 🔍
- **Decisión:** login y registro corren dentro de `withAuthLock`, igual que refresh y logout. Si no, el 401 de un
  refresh en vuelo puede llegar después del login y borrar la cookie recién creada (Q24 de 001). Toca
  `src/api/session`: revisión línea por línea.
- **Descartada:** deshabilitar el formulario hasta que termine el refresh de esta pestaña (no cubre otra pestaña).

### Q5 — Caché entre usuarios
- **Decisión (ingeniero):** el caché de TanStack Query se vacía cada vez que cambia el `userId` de la sesión, no
  solo en el logout, y también cuando el logout llega desde otra pestaña. Con test.
- **Descartada:** vaciarlo solo en el logout (un usuario podría ver el timeline o los `likedByMe` de otro).

### Q6 — Formularios
- **Decisión:** React puro, con validación propia.
- **(ingeniero)** Accesibles: label en cada input, errores con `aria-invalid` y `aria-describedby`, foco en el primer
  campo con error tras un envío fallido y botón deshabilitado mientras envía. Los tests usan `getByLabelText`.
- **Descartada:** `react-hook-form` + `zod` (dos dependencias para seis campos, y duplica reglas del contrato).

### Q7 — Idioma de los errores
- **Decisión:** el front traduce los errores conocidos; el texto del backend es el último recurso y los errores
  inesperados muestran el `requestId`.
- **(ingeniero)** Se traduce según status y `errors[].field`, nunca según el texto del mensaje.
- **Descartada:** mostrar siempre el texto del backend (mezcla idiomas).

### Q8 — Destino del logout voluntario
- **Decisión:** va a `/login` sin `next`. `next` queda para sesiones vencidas y accesos sin sesión.
- **Descartada:** conservar la ruta (otra persona que entre caería en la última página del anterior).

### Q9 — Logout en la interfaz
- **Decisión:** menú de usuario con avatar, nombre y `@usuario`: al pie de la barra lateral en desktop y tablet, y en
  una barra superior en mobile. Sin diálogo de confirmación.

### Q10 — Tests
- **Decisión:** Vitest + MSW en esta lane; el E2E registro → login → ruta protegida → logout es de
  `006-e2e-auth`. Se prueba a mano contra el stack real.
- **(ingeniero)** La prueba manual incluye Safari real: login, recarga y la sesión sigue. El motor se prueba en CI
  con el proyecto `webkit` (corrección de Q10 de 001), así que no depende solo de la prueba manual.

## Ronda 2

### Q11 — Cuándo validar
- **Decisión:** al enviar; después del primer envío fallido, cada campo con error se revalida mientras se escribe.
- **Descartada:** validar desde la primera tecla (marca errores a mitad de tipeo).

### Q12 — Qué valida el front
- **Decisión:** el registro replica el contrato: email, usuario de 3 a 15 caracteres `A-Za-z0-9_`, nombre de 1 a 50 y
  password de 8 caracteres a 72 bytes en UTF-8. El login solo exige campos no vacíos.

### Q13 — Arranque
- **Decisión:** todas las rutas, públicas incluidas, muestran un loader hasta saber si hay sesión. Si el refresh
  falla por red o 5xx aparece "Reintentar", salvo en `/login` y `/register`, que muestran el formulario.
- **(ingeniero)** El loader lleva `role="status"`.
- **Descartada:** mostrar las páginas públicas como anónimo mientras tanto (pediría los datos dos veces).

### Q14 — `/login` y `/register` con sesión abierta
- **Decisión:** redirigen a `next` validado, o a `/`, reemplazando la entrada del historial. Es el mismo camino que
  después de un login exitoso.

### Q15 — `next` entre login y registro
- **Decisión:** los enlaces entre ambas pantallas conservan `next`, y "Iniciar sesión" desde una página pública lo
  lleva.
- **(ingeniero)** `safeNext` se aplica en el momento de redirigir, no solo al leer el `next`.

### Q16 — Logout que falla en el servidor
- **Decisión:** dos reintentos automáticos (XIII lo permite para logout) y, si sigue fallando, un aviso en `/login`
  con "Reintentar". La cookie sigue viva en el servidor, lo que importa en una computadora compartida.
- **Riesgo aceptado (ingeniero):** "Reintentar" cierra la sesión que tenga el navegador **en ese momento**. Si el primer
  intento falló y después alguien entró en otra pestaña, cierra esa: la cookie es una sola y los login no se anuncian
  entre pestañas (Q18 de 001). Se acepta porque falla del lado seguro: cierra de más, nunca deja una sesión abierta.
- **Corrección (ingeniero, 2026-12-16): el logout sobrevive a que la página se vaya.**
  - **Problema:** el request espera el lock de sesión. Si la pestaña navegaba o se cerraba antes de que saliera, el servidor
    no se enteraba y la cookie volvía a abrir la sesión. `keepalive` no alcanza: protege un request que ya salió.
  - **Decisión:** el clic guarda en `localStorage`, en el momento, una marca de logout pendiente
    (`src/api/session/pendingLogout.ts`). Toda renovación la mira dentro del lock: si está, primero cierra la sesión en el
    servidor y no la abre. La marca se borra cuando el servidor confirma o cuando alguien inicia sesión.
  - **Si el servidor no responde**, la renovación falla como cualquier otra ("Reintentar") y la marca queda: la app no
    vuelve a abrir esa sesión.
  - **Queda:** si la pestaña se cierra y nadie vuelve a abrir la app, el servidor acepta esa cookie hasta que venza. Si el
    navegador bloquea `localStorage`, vale lo de antes.
  - **Descartadas:** mostrar "Cerrando sesión…" hasta que salga el request (cambia Q8 y no cubre cerrar la pestaña);
    mandarlo sin esperar el lock (reabre H2).
  - **Tests:** `logout.test.ts` y `e2e/auth.spec.ts`, que navega y que cierra la pestaña justo después del clic. Vistos en
    rojo en Chromium.
- **Descartada:** ignorar el error.

### Q17 — Sesión vencida
- **Decisión:** "Tu sesión venció, volvé a entrar" aparece solo si había sesión en esa pestaña y terminó sin
  logout. No aparece al entrar directo a una ruta protegida.

### Q18 — Logout desde otra pestaña 🔍
- **Decisión:** una pestaña en ruta protegida va a `/login` sin `next`; una en ruta pública se queda como
  visitante. La capa de sesión informa el motivo del cierre para distinguirlo de una sesión vencida.

### Q19 — Campos de password
- **Decisión:** botón mostrar/ocultar y sin "repetir password". Tras un 401 se conserva el email, se vacía la
  password y el foco va ahí.
- **(ingeniero)** `autocomplete`: `email` y `current-password` en login; `email`, `username` y `new-password` en
  registro. El botón mostrar/ocultar es `type="button"`, con `aria-label` y `aria-pressed`.

### Q20 — Navegación
- **Decisión:** con sesión, Inicio, Buscar y Perfil (`/u/<usuario>`); sin sesión, solo Buscar. El botón para
  twittear lo agrega la lane que traiga ese formulario.

### Q21 — Estilo
- **Decisión:** aspecto propio y sobrio con Tailwind, "x-challenge" como nombre en texto. Cada página define su
  `document.title`. La 404 es pública y se muestra dentro del layout.
- **Descartada:** logo o marca de X; modo oscuro.

## Clarify y analyze

### Q24 — Sesión vencida en una página pública
- **Decisión (ingeniero):** va a `/login?next=…` con "Tu sesión venció", igual que desde una ruta protegida. Es
  coherente con Q3 de 001 (un bearer vencido da 401 también en rutas públicas) y con XIII.4. La redirección ocurre una
  sola vez: después se puede volver a navegar como visitante.
- **Descartada:** quedarse en la página como visitante. La propuso la IA en `/speckit-clarify` y contradecía la
  constitución (XIII.4); lo detectó `/speckit-analyze`.

## Cierre

### Q22 — Backend caído detrás de nginx
- **Decisión:** `proxy_connect_timeout` de 3 s en `frontend/nginx.conf`. Con Q13 y Q4, la espera de unos 30 s
  afectaría a toda la app.

### Q23 — Tope de 8 s en las llamadas de sesión 🔍
- **Decisión (ingeniero):** el refresh de arranque lleva `AbortSignal.timeout(8000)` en el cliente. Si vence, se
  trata como error de red (Q13: "Reintentar"). Así no depende de nginx: en dev el proxy es Vite.
- **(ingeniero, tras el analyze)** El mismo tope vale para login, registro, logout y los refresh durante el uso: un
  servidor que acepta la conexión y no contesta dejaba el formulario en "Enviando…" sin límite. Si el registro vence,
  se muestra "No sabemos si se creó tu cuenta. Probá iniciar sesión.", con test.
- **Precisión:** ese mensaje vale si el pedido llegó a salir. Si vence esperando el lock, es un error de red común.
- **Riesgo aceptado (ingeniero), extensión de Q14 de 001:** un refresh cortado por el tope, en el arranque o durante el
  uso, puede haber sido procesado. Si el servidor rotó el token y la respuesta no llegó, el refresh siguiente presenta
  el token viejo: cuenta como reuso, se revoca esa sesión, queda el WARN en el log y hay que volver a entrar. Q14 lo
  aceptaba para una respuesta perdida en la red; con el tope también pasa si el servidor tarda más de 8 s.

## Hallazgos

### H1 — Un request de un usuario podía reenviarse como otro 🔍
- **Hallazgo:** bug de seguridad latente de 001-auth, detectado en el plan de 007. Ante un 401, el interceptor reenvía
  el request con el token vigente en ese momento, sin mirar de quién es. Si un POST de A recibe 401 cuando B ya inició
  sesión, se enviaba **como B**. También pasa si el refresh devuelve la sesión de B, porque las pestañas comparten la
  cookie. Hasta ahora no era alcanzable desde la UI: no había pantallas para cambiar de usuario.
- **Decisión:** cada request guarda el `userId` con el que salió y no se reenvía si el usuario actual es otro. Con test
  del caso A → B (T006).
- Además, el 401 de un reenvío tardío cerraba la sesión vigente aunque fuera posterior: solo la cierra si el token en
  memoria sigue siendo el que usó ese reenvío.

### H2 — Un refresh en vuelo reabría la sesión después del logout 🔍
- **Hallazgo:** detectado al escribir los tests de T007. El logout borraba el token, pero la respuesta de un refresh ya
  pedido traía uno nuevo y la persona quedaba adentro otra vez. Dos casos:
  1. el refresh **ya había salido** y la respuesta llegaba después del logout;
  2. el refresh **todavía esperaba el lock** y salía después del logout. El primer arreglo no lo cubría.
- **Decisión:** la sesión cuenta sus cierres (acá o en otra pestaña). Cada refresh anota cuántos había cuando **se pidió**,
  no cuando salió, y compara antes de enviar y al recibir. Si hubo otro cierre, no se envía o se descarta: no reabre la
  sesión ni cambia el motivo del cierre. Un test por caso.
