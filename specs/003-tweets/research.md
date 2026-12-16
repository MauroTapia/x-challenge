# Research — 003-tweets

No unknowns were left in the Technical Context. These are the technical choices; product ones are in
[decisions.md](./decisions.md).

## R1 — Read query
- **Decision**: `JdbcClient` with one `SELECT` that joins `users`, counts `likes` in a scalar subquery and uses `EXISTS`
  for the viewer. Shared by the single read and the list, so the `deleted_at IS NULL` filter is written once.
- **Rationale**: one round trip per page; `likes_tweet_idx` serves the count and the `likes` primary key the `EXISTS`.
  An anonymous viewer is a null id, for which `EXISTS` is false.
- **Alternatives**: `LEFT JOIN likes … GROUP BY` (aggregates before `LIMIT`); JPQL (cannot name tables of other modules,
  which have no entity here).

## R2 — Keyset
- **Decision**: row comparison `(t.created_at, t.id) < (:createdAt, :id)`, `ORDER BY created_at DESC, id DESC`,
  `LIMIT limit + 1` for `CursorPage.of`. The first page omits the comparison.
- **Rationale**: matches `tweets_author_created_idx` column by column, so PostgreSQL seeks instead of scanning.
- **Alternatives**: `OFFSET`, forbidden by VI.

## R3 — Timestamps
- `Instant` is bound as `OffsetDateTime` in UTC (the PostgreSQL driver does not take `Instant`). `createdAt` is truncated
  to microseconds when created (D10), so cursor values are exact.

## R4 — Length in code points
- `java.util.regex` matches code points, so `@Pattern("[\\s\\S]{0,280}")` counts what `char_length` counts (D4). No custom
  validator needed.

## R5 — Soft delete
- Load, check, set `deleted_at` by dirty checking. Two simultaneous deletes by the author both answer 204 and at worst the
  second timestamp wins by milliseconds; a lock is not worth it.
