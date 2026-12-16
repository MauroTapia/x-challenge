# Research: 002-profile-search

### R1 — Profile with counts in one query
- **Decision**: `JdbcClient` in `users/infrastructure/UserQueries`, one `SELECT` with a scalar subquery per count and
  an `EXISTS` for `followedByMe`.
- **Rationale**: no N+1 and no cycle `users ↔ social`; constitution III allows the read. Each subquery uses an existing
  index (`follows` PK, `follows_followee_idx`, `tweets_author_created_idx`, partial on `deleted_at IS NULL`).
- **Alternatives**: joins with `GROUP BY` (multiply rows between follows and tweets); calls to other modules (cycles);
  native query with interface projection in `UserRepository` (untyped aliases, same SQL).

### R2 — Anonymous viewer
- **Decision**: bind `NULL` as a UUID (`cast(:viewerId as uuid)`); `follower_id = NULL` is never true, so `EXISTS` is
  false. One query for both cases. One's own profile is false by the table's `follows_not_self` check.
- **Alternatives**: two queries.

### R3 — Edit
- **Decision**: JPQL `update User … set x = coalesce(:x, x) where id = :id`; when
  the account is gone nothing is updated and the read that follows finds no profile → 401 (D9).
- **Rationale**: atomic: two concurrent edits of different fields do not undo each other, as a full-row entity save
  would. No setters on `User`. The profile read afterwards in the same transaction sees the change.
- **Alternatives**: entity method plus `@DynamicUpdate`.

### R4 — Search
- **Decision**: `username ILIKE :pattern OR display_name ILIKE :pattern`, pattern `%` + escaped text + `%`, with
  `(created_at, id) < (:createdAt, :id)` from page 2 on, `ORDER BY created_at DESC, id DESC LIMIT limit + 1`.
- **Rationale**: the trigram indexes of the initial schema serve selective texts; the new `(created_at DESC, id DESC)`
  index serves texts of 1–2 letters and common ones, where the trigrams do not help. PostgreSQL chooses. Backslash is
  the default escape of `ILIKE`.
- **Alternatives**: HQL `ilike` on the entity (loads the password hash to show a name).

### R5 — Validation
- **Decision**: `@Pattern("[^\\x00]{0,160}")`: Java regex counts code points, as JSON Schema and `VARCHAR` do, and the
  class excludes NUL (D8). `@Validated` on the controller, so an invalid `q` goes through `ConstraintViolationException`
  and comes out with `errors[]` (V.1); without it Spring throws `HandlerMethodValidationException`, whose Problem has no
  `errors`.

### R6 — Altered cursor
- **Decision**: `CursorCodec` rejects dates outside years 0001–9999 with its usual 400. A well-formed cursor with an
  absurd date is otherwise sent to PostgreSQL, which cannot store it: a 500. Shared file, own commit; it serves every
  list.

## Query plans (T014)

PostgreSQL 16 with 100 000 users, 200 000 follows and 200 000 tweets, `EXPLAIN ANALYZE`:

| Query | Plan | Time |
|---|---|---|
| Profile | index on every table: `users_username_lower_uk`, `follows_followee_idx`, `follows_pkey`, `tweets_author_created_idx` | 0.4 ms |
| Search, selective text (`abcde`) | both trigram indexes, then a sort | 6 ms |
| Search, 2 letters, page 2 (`ab`) | `users_created_idx`, stops at 21 rows | 0.2 ms |
| Search, 2 letters, no match (`zz`) | whole table: no index can answer it | 53 ms |

The last one is the worst case and grows with the table; it is far below the 1 second of SC-004 at the MVP scale.
