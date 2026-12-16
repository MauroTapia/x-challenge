# 005-timeline-seed — Decisiones

Tomadas por el agente sin grill, por pedido del ingeniero: la opción más simple que cumple el contrato, la
constitución y `docs/rfc.md`. Cada una lleva la alternativa descartada.

### D1 — El seed es un script SQL, no código de la aplicación
- **Decisión:** `scripts/seed.sql`, que `scripts/seed.sh` ejecuta con `psql` dentro del contenedor `db`.
- **Por qué:** ningún módulo escribe tablas ajenas, así que la regla III se cumple y `TableOwnershipTest` queda igual.
  No agrega código de demo ni un flag peligroso al jar de producción.
- **Ojo:** el test solo mira `src/main/java` por módulo, así que no ve este script. No es un módulo, sino una
  herramienta de desarrollo, pero escribe `users`, `tweets`, `follows` y `likes`: si cambia el esquema, hay que
  actualizarlo. `SeedIT` lo corre contra las migraciones reales y avisa si se rompe.
- **Excepción justificada, aceptada por el ingeniero (2026-12-16):** `scripts/seed.sql` escribe tablas de varios módulos
  (`users`, `tweets`, `follows`, `likes`). Vale solo para este script, que carga datos de demo y no forma parte de la
  aplicación. En `src/main/java` la regla III sigue igual: cada tabla la escribe solo su módulo.
- **Descartado:** un `CommandLineRunner` en Java (o viola la regla, o la esquiva desde un paquete sin dueño); un
  seeder por módulo (toca `tweets/**` y `social/**`, que están en otras lanes); un script contra la API (los endpoints
  de tweets y social no están en esta rama, no sería idempotente y todos los tweets tendrían la hora actual).

### D2 — Idempotencia con ids fijos y `ON CONFLICT DO NOTHING`
- **Decisión:** ids fijos con prefijo `5eed0000`. Repetir el seed no cambia filas existentes: un tweet de demo borrado
  sigue borrado. Un follow o like de demo que alguien quitó sí se repone, porque su fila ya no existe.
- **Usernames ocupados:** si una persona ya registró uno de los usernames o emails de demo, esa cuenta no se toca y el
  resto se carga sin ese usuario.
- **Descartado:** borrar y volver a cargar (destruye lo que el evaluador haya hecho).

### D3 — Password de demo compartida, con el hash BCrypt escrito en el SQL
- **Decisión:** todos los usuarios de demo usan `demo1234`, documentada en el README. El hash está precalculado.
- **Por qué:** el enunciado pide credenciales de ejemplo. No es un secreto: es pública a propósito, y el script solo
  apunta a la base del compose local.
- **Descartado:** `pgcrypto` para calcularlo en la base: suma una extensión solo para el seed.

### D4 — El timeline no filtra replies
- **Decisión:** la query no mira `parent_id`. Hoy nada crea replies y el contrato no expone `parentId`.
- **A decidir en el bonus de hilos:** si una reply aparece en el timeline.

### D5 — Cursor con fecha imposible → 400, arreglado en `shared`
- **Decisión:** `CursorCodec` rechaza fechas que PostgreSQL no puede guardar. Sin esto, un cursor manipulado llega a la
  query y responde 500. Va en un commit aparte (`fix(shared)`) y sirve a todas las listas.
- **Descartado:** atajarlo solo en `timeline`: las demás listas seguirían respondiendo 500.

### D6 — Una sola query SQL en `timeline/infrastructure`
- **Decisión:** `TimelineRepository` con `JdbcClient`: lee `tweets`, `users`, `follows` y `likes`, y calcula
  `likeCount` y `likedByMe` en la misma query. Sin entidades, sin N+1 y sin clases de otros módulos.
- **Índices:** alcanzan los existentes (`tweets_author_created_idx`, PK de `follows`, `likes_tweet_idx`, PK de
  `likes`). No hay migración.
- **Descartado:** un método por módulo en `application` (N+1, y esas clases todavía no existen).

### D7 — El servicio recibe `Viewer` y rechaza al anónimo
- **Decisión:** `SecurityConfig` ya exige sesión en `/timeline` y no cambia. Además, `TimelineService` responde 401 si el
  `Viewer` es anónimo, para no depender solo de la configuración de rutas.
