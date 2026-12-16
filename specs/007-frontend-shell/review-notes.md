# 007-frontend-shell — Notas para la revisión

Una entrada por tarea 🔍 desde T008, y todo lo que decidí sin consultarte. T002–T007 las revisaste en el momento.

## T008 🔍 — `useAuth()` dice por qué terminó la sesión (`20930cb`)
- **Decidí:** nada nuevo; la aprobaste antes de commitear.
- **Mutantes:** 5 detectados. Un sexto mostró una guarda innecesaria, que saqué.

## T009 🔍 — Nada de un usuario le queda al siguiente (`719b208`)
- **Qué hace** (`src/auth/AuthProvider.tsx`): cuando cambia el `userId`, vacía el caché de TanStack Query **antes** de
  publicar el estado nuevo, y vuelve a montar las páginas con `key={userId}`.
- **Decidí:** comparar contra el usuario anterior dentro del listener de `onChange`. Un refresh del mismo usuario no
  vacía ni vuelve a montar nada.
- **Mirá:** las dos mitades hacen falta. Sin vaciar, Bob ve los datos de Ada que quedaron en caché. Sin volver a
  montar, una página que no lee la sesión no se entera del cambio y sigue mostrando lo de Ada, borradores incluidos.
- **Mutantes:** sin vaciar, sin volver a montar, y vaciando en cada refresh. Los tres caen. El segundo sobrevivió a mi
  primera versión del test, porque la página de prueba leía la sesión; la cambié por una que no.
- **Consecuencia que ya aceptaste (R4):** al vencer la sesión se pierde lo que estaba a medio escribir.

## Resuelto: un logout se podía perder si la pestaña se cerraba enseguida

**Resuelto (2026-12-16):** primero se aceptó como riesgo y después el ingeniero pidió arreglarlo. La solución no es
ninguna de las tres opciones de abajo: ver la corrección de Q16 en `decisions.md`. Lo que sigue describe el problema original.

- **Qué pasa:** la pantalla muestra la sesión cerrada al instante (Q8), pero el request de logout sale después: unos
  16 ms en la medición que hice, y más si otra pestaña tiene el lock de sesión. Si la pestaña se cierra o navega en ese
  hueco, el servidor no se entera y la cookie sigue abriendo la sesión. No hay aviso, porque ya no hay página.
- **Cómo lo vi:** recorriendo el quickstart. Un E2E que cierra la pestaña justo después del clic falló 10 de 10 en
  desktop y 10 de 10 en mobile (Chromium); en WebKit pasó 10 de 10. Ese test no quedó en el repo.
- **Qué hice** (`e49f9a9`, **código de sesión sin tarea propia, mirala**): `keepalive: true` en el request de logout, para
  que el navegador lo termine aunque la página se vaya. **No cierra el hueco.** Tampoco pude ver su efecto en un
  navegador: si la pestaña se cierra con el request ya enviado, el logout llega con `keepalive` y sin él (30 de 30 en
  los dos casos). El test unitario solo prueba que la opción se pasa.
- **Opciones:** (a) aceptarlo y anotarlo en Q16; (b) mostrar "Cerrando sesión…" hasta que el request salga, con un tope;
  (c) mandar el logout sin esperar el lock, que reabre la carrera con un refresh en curso (H2).
- **Recomiendo (b)** si importa el caso de la computadora compartida; cambia Q8, por eso no lo hice solo.

## Decisiones que tomé sin consultarte

**Sesión y rutas**
- `SessionGate` redirige una sola vez cuando la sesión vence, con `replace`. Sin esa guarda queda en un loop infinito.
- El "Reintentar" del arranque pasó de `ProtectedRoute` a `SessionGate`: ahora también cubre las páginas públicas. En
  `/login` y `/register` no se muestra, para no tapar el formulario.
- `afterSignIn` ignora mayúsculas y la barra final al comparar con `/login` y `/register`.
- "Cerrar sesión" navega a `/login` desde el propio menú. Desde una página pública nada más lo haría.

**Formularios**
- Login y registro van fuera del layout, con un link "x-challenge" a `/search`.
- El login tiene reglas propias (`LOGIN_RULES`): no repite las reglas de contraseña del registro.
- El autocompletado de "Nombre" es `name`.
- La ayuda de un campo se oculta si el error empieza con el mismo texto. Ese cambio quedó dentro de `88c2a14`, cuyo
  título habla solo del ancho del menú.
- Un error que no conocemos muestra el texto del servidor, como último recurso (Q7).

**Layout**
- La barra lateral mide 176 px desde 640 px y 256 px desde 1024 px; el scaffolding tenía 80 px, donde no entran los
  textos.
- Agregué un link "Ir al contenido" para teclado, que no estaba pedido.
- En teléfonos angostos, "Iniciar sesión" y "Crear cuenta" pasan a dos renglones.
- La 404 lleva a Inicio si hay sesión, y a Buscar si no.
- El aviso de logout fallido es `role="alert"`; el de sesión vencida es `role="status"`.

## Cosas que conviene saber
- El aviso "No pudimos cerrar tu sesión" tarda unos 8,4 s con el backend apagado detrás de nginx, por los reintentos de
  Q16. Con el proxy de Vite tarda 1,3 s.
- Después de un error general del formulario, el foco puede perderse: el botón estaba deshabilitado mientras enviaba.
- Supuse un bug de autocompletado (dos campos que cambian juntos). El test pasó con el código viejo: no existía. Dejé el
  test como protección.

## Quickstart "By hand" (T035)

Lo corrí con un script de Playwright contra el stack de Docker, en Chromium y en WebKit; no lo hizo una persona.

| Paso | Chromium | WebKit | Detalle |
|---|---|---|---|
| 1 a 6 | ok | ok | en el 3, el script espera la respuesta del logout antes de recargar (ver "Para decidir") |
| 7, backend detenido | ok | ok | "Reintentar" a los 3,3 s con nginx; 0,1 s con Vite |
| 8, backend que no contesta | ok | ok | 8,3 a 8,4 s, con nginx y con Vite |
| 9, logout con el backend detenido | ok | ok | sale en menos de 0,1 s; el aviso, a los 8,4 s |
| 10, sesión vencida | no corrido | no corrido | los placeholders no hacen requests; lo cubre `SessionNotice.test.tsx` |
| 11, 320 px y teclado | ok | ok | con teclado probé el login; el registro, no |

Este recorrido encontró dos cosas que los tests no veían: el logout que se pierde y la barra de visitantes, que medía
363 px en una pantalla de 320 (arreglada en `312df67`, con su E2E).

**Falta T036:** Safari de verdad, que es tuya. El WebKit de Playwright no es Safari.
