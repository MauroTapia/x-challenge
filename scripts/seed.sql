-- Demo data: 12 users with crossed tweets, follows and likes. Run it with scripts/seed.sh (see README, "Seed").
--
-- Idempotent: fixed ids and ON CONFLICT DO NOTHING, so a second run changes no existing row (decisions D2).
-- Plain SQL without psql commands: SeedIT runs this same file through JDBC.
-- This is a development tool, not application code: no module writes another module's tables (decisions D1).
-- Every user has the password demo1234. It is public on purpose: never load this into a real environment (D3).

INSERT INTO users (id, username, email, password_hash, display_name, bio, created_at)
SELECT ('5eed0000-0000-4000-8000-' || lpad(n::text, 12, '0'))::uuid,
       username,
       username || '@example.com',
       '$2a$10$Bdg.CmteRaS/JvqSotNC9OYxZojk48y489gYQf0v34qPBu4jDmvXi', -- BCrypt of demo1234
       display_name,
       bio,
       now() - interval '30 days' - n * interval '1 day'
FROM (VALUES
    (1, 'ana_dev', 'Ana Ferreyra', 'Backend, mate y tests que fallan por la razón correcta.'),
    (2, 'bruno_ux', 'Bruno Salas', 'Diseño interfaces que no necesitan manual.'),
    (3, 'carla_data', 'Carla Núñez', 'Datos, gráficos y preguntas incómodas.'),
    (4, 'diego_ops', 'Diego Paz', 'Si no está automatizado, todavía no está terminado.'),
    (5, 'eli_front', 'Eli Romero', 'CSS a mano alzada. Accesibilidad primero.'),
    (6, 'fede_qa', 'Fede Molina', 'Rompo cosas para que no las rompas vos.'),
    (7, 'gabi_pm', 'Gabi Torres', 'Menos reuniones, más entregas chicas.'),
    (8, 'hugo_sec', 'Hugo Ledesma', 'Seguridad. No, tu password no es buena.'),
    (9, 'ines_ml', 'Inés Cabrera', 'Modelos, métricas y mucho café.'),
    (10, 'juan_movil', 'Juan Ortiz', 'Apps que andan sin señal.'),
    (11, 'kari_sre', 'Kari Bianchi', 'Duermo mejor cuando las alertas son pocas y claras.'),
    (12, 'leo_junior', 'Leo Vega', 'Aprendiendo en público.')
) AS demo (n, username, display_name, bio)
ON CONFLICT DO NOTHING;

-- m: position of the tweet, oldest first. n: its author. The join skips the authors that were not created because
-- someone already had their username or email.
INSERT INTO tweets (id, author_id, content, created_at)
SELECT ('5eed0000-0000-4000-9000-' || lpad(m::text, 12, '0'))::uuid,
       u.id,
       content,
       now() - interval '20 minutes' - (48 - m) * interval '3 hours 17 minutes'
FROM (VALUES
    (1, 1, 'Arranco proyecto nuevo: primero el contrato de la API, después el código.'),
    (2, 2, 'Un formulario con tres campos menos convierte mejor que cualquier botón nuevo.'),
    (3, 3, 'Hoy descubrí que la mitad del dashboard no lo miraba nadie. Lo borramos.'),
    (4, 4, 'Migramos el último cron manual. Nadie lo va a extrañar.'),
    (5, 5, 'Recordatorio: un div con onClick no es un botón.'),
    (6, 6, 'El bug solo aparece los martes. Es martes.'),
    (7, 7, 'Cortamos la feature en tres partes y la primera ya está en producción.'),
    (8, 8, 'Rotar secretos no es un plan de emergencia, es una rutina.'),
    (9, 9, 'El modelo más simple volvió a ganar. No aprendo más.'),
    (10, 10, 'Probé la app en el subte. Ahora sé qué arreglar.'),
    (11, 11, 'Semana de guardia sin una sola alerta falsa. Récord.'),
    (12, 12, 'Primer pull request aprobado. Solo 14 comentarios 😅'),
    (13, 1, 'Paginación por cursor: el día que entran tweets nuevos mientras scrolleás, la agradecés.'),
    (14, 2, 'Si el usuario pregunta dónde está, el problema no es el usuario.'),
    (15, 3, 'La media miente. Mostrame la distribución.'),
    (16, 4, 'Docker compose up y a otra cosa. Así debería ser siempre.'),
    (17, 5, 'Mobile first no es achicar el escritorio.'),
    (18, 6, 'Un test que nunca viste fallar no prueba nada.'),
    (19, 7, 'La mejor reunión de hoy fue la que cancelamos.'),
    (20, 8, 'Guardar tokens sin hashear es dejar la llave en la puerta.'),
    (21, 9, 'Tres horas limpiando datos, diez minutos entrenando.'),
    (22, 10, 'Reintentar sin backoff es atacarte a vos mismo.'),
    (23, 11, 'Un buen runbook se escribe pensando en alguien con sueño.'),
    (24, 12, 'Hoy entendí para qué sirven los índices. Mi query pasó de 4 s a 3 ms.'),
    (25, 1, '¿OFFSET 100000? No, gracias.'),
    (26, 2, 'El estado vacío también es una pantalla. Diseñala.'),
    (27, 3, 'Correlación no es causalidad, pero es un buen comienzo de charla.'),
    (28, 4, 'El mejor deploy es el que no se nota.'),
    (29, 5, 'Probé la página solo con teclado. Recomiendo la experiencia, duele.'),
    (30, 6, 'Encontré un caso borde que tenía su propio caso borde.'),
    (31, 7, 'Decir que no a una feature también es entregar valor.'),
    (32, 8, 'Los mensajes de error no deberían contarle al atacante qué salió mal.'),
    (33, 9, 'Si no podés explicar la métrica, no la optimices.'),
    (34, 10, 'Offline no es un error, es un estado.'),
    (35, 11, 'Subimos el timeout y el problema se escondió. No se fue: se escondió.'),
    (36, 12, '¿Alguien tiene un buen recurso para aprender SQL en serio?'),
    (37, 1, 'PostgreSQL alcanza. Casi siempre PostgreSQL alcanza.'),
    (38, 2, 'Le mostré el prototipo a cinco personas y las cinco tocaron lo mismo. No era un botón.'),
    (39, 3, 'Publicamos el reporte con los supuestos arriba de todo, no en la letra chica.'),
    (40, 4, 'Borré 400 líneas de YAML. Gran día.'),
    (41, 5, 'El contraste de ese gris claro sobre blanco no lo ve nadie. Literalmente.'),
    (42, 6, 'Verde en CI, verde en local, rojo en la demo. Clásico.'),
    (43, 7, 'Objetivo de la semana: terminar lo empezado antes de empezar otra cosa.'),
    (44, 8, 'Activen el segundo factor. Ahora. Los espero.'),
    (45, 9, 'Dato del día: el 80 % del proyecto fue ponerse de acuerdo en qué medir.'),
    (46, 10, 'La batería del usuario también es parte de tu presupuesto.'),
    (47, 11, 'Post mortem sin culpables: lo que falló fue el proceso, y ya lo arreglamos.'),
    (48, 12, 'Hoy hice mi primer deploy solo. Nadie murió 🎉')
) AS demo (m, n, content)
JOIN users u ON u.id = ('5eed0000-0000-4000-8000-' || lpad(n::text, 12, '0'))::uuid
ON CONFLICT DO NOTHING;

-- Everyone follows five others; ana_dev (1), the user in the README, follows a few more.
WITH demo AS (
    SELECT id, right(id::text, 12)::int AS n FROM users WHERE id::text LIKE '5eed0000-0000-4000-8000-%'
)
INSERT INTO follows (follower_id, followee_id, created_at)
SELECT a.id, b.id, now() - interval '20 days' - (a.n * 12 + b.n) * interval '1 minute'
FROM demo a
JOIN demo b ON (b.n - a.n + 12) % 12 IN (1, 2, 3, 5, 8) OR (a.n = 1 AND b.n BETWEEN 2 AND 10)
ON CONFLICT DO NOTHING;

-- A fixed rule that spreads likes unevenly, so counters differ. Nobody likes their own tweets.
WITH demo AS (
    SELECT id, right(id::text, 12)::int AS n FROM users WHERE id::text LIKE '5eed0000-0000-4000-8000-%'
), demo_tweet AS (
    SELECT id, author_id, created_at, right(id::text, 12)::int AS m
    FROM tweets
    WHERE id::text LIKE '5eed0000-0000-4000-9000-%'
)
INSERT INTO likes (user_id, tweet_id, created_at)
SELECT d.id, t.id, t.created_at + d.n * interval '1 minute'
FROM demo d
JOIN demo_tweet t ON t.author_id <> d.id AND (d.n * 5 + t.m * 7) % 11 < 1 + t.m % 5
ON CONFLICT DO NOTHING;
