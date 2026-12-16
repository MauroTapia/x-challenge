# 007-frontend-shell — Notas para la revisión

Una entrada por tarea 🔍 desde T008, y todo lo que decidí sin consultarte. T002–T007 las revisaste en el momento.

## T008 🔍 — `useAuth()` dice por qué terminó la sesión (`20930cb`)
- **Decidí:** nada nuevo; la aprobaste antes de commitear.
- **Mutantes:** 5 detectados. Un sexto mostró una guarda innecesaria, que saqué.

## T009 🔍 — Nada de un usuario le queda al siguiente
- **Qué hace** (`src/auth/AuthProvider.tsx`): cuando cambia el `userId`, vacía el caché de TanStack Query **antes** de
  publicar el estado nuevo, y vuelve a montar las páginas con `key={userId}`.
- **Decidí:** comparar contra el usuario anterior dentro del listener de `onChange`. Un refresh del mismo usuario no
  vacía ni vuelve a montar nada.
- **Mirá:** las dos mitades hacen falta. Sin vaciar, Bob ve los datos de Ada que quedaron en caché. Sin volver a
  montar, una página que no lee la sesión no se entera del cambio y sigue mostrando lo de Ada, borradores incluidos.
- **Mutantes:** sin vaciar, sin volver a montar, y vaciando en cada refresh. Los tres caen. El segundo sobrevivió a mi
  primera versión del test, porque la página de prueba leía la sesión; la cambié por una que no.
- **Consecuencia que ya aceptaste (R4):** al vencer la sesión se pierde lo que estaba a medio escribir.
