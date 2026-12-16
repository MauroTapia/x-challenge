# Research: Home timeline and demo seed

### R1 — Query shape
- **Decision**: `tweets` joined to `users`, `author_id IN (SELECT followee_id … UNION ALL SELECT :viewer)`, keyset
  `(created_at, id) < (:createdAt, :id)`, `ORDER BY created_at DESC, id DESC LIMIT :limit + 1`. `likeCount` and
  `likedByMe` are scalar subqueries in the select list.
- **Rationale**: a semi-join cannot duplicate a tweet; PostgreSQL enters `tweets_author_created_idx` once per author.
- **Alternatives**: `author_id = :viewer OR author_id IN (…)`: the `OR` with a subquery prevents the index join. A join
  with `follows` plus `UNION` of the own tweets: longer, same result. `LATERAL` with a limit per author: better with
  very prolific authors, not needed at MVP scale.

### R2 — `JdbcClient`, not JPA
- **Decision**: `JdbcClient` in a `@Repository` class mapping to the `TimelineTweet` record.
- **Rationale**: the module owns no table, and mapping someone else's to an entity is forbidden (III). `JdbcClient` is
  already allowed only in `infrastructure` by `ArchitectureTest`.
- **Detail**: the PostgreSQL driver does not accept an `Instant` parameter; it is sent as `OffsetDateTime` in UTC.

### R3 — Layer of the read model
- **Decision**: `TimelineTweet` in `domain`; `TimelineService` returns `CursorPage<TimelineTweet>`; the controller maps
  to `TimelineTweetResponse`, the contract's `Tweet`.

### R4 — Cursor dates out of range
- **Decision**: `CursorCodec.decode` accepts dates from 1970 to 9999; anything else is an invalid cursor (D5).
- **Rationale**: `Instant` reaches year 1 000 000 000 and PostgreSQL stops at 294276, which ends in a 500.

### R5 — Running the seed
- **Decision**: `docker compose exec -T db psql --single-transaction -v ON_ERROR_STOP=1 < scripts/seed.sql`, wrapped in
  `scripts/seed.sh`, which first waits for Flyway to create the tables.
- **Rationale**: needs only Docker, like the rest of the Runbook; works with the whole stack and with `db` alone plus
  `spring-boot:run`. One transaction: all the demo data or none.
- **Alternatives**: in [decisions.md](./decisions.md) D1.

### R6 — Testing the seed
- **Decision**: `SeedIT` runs the same `seed.sql` through JDBC against the migrated Testcontainers database, so the file
  has no `psql` meta-commands. The wrapper is checked by hand with the quickstart.

### R7 — Query plan, checked
With 2 000 users, 200 000 tweets and 300 000 likes, a reader who follows 60 people and a cursor in the middle:
`tweets_author_created_idx` is used once per author with the keyset as index condition, followed by a top-N sort, and
the like subqueries run only for the 21 rows of the page. Execution: 1.7 ms. No new index is needed.
