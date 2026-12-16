# Research — 004-social

No open unknowns: stack and rules come from the constitution. Choices with their alternatives are in
[decisions.md](./decisions.md); this file keeps the technical facts behind them.

## R1 — Idempotent insert
- **Decision**: native `INSERT … ON CONFLICT DO NOTHING` in a `@Modifying` query.
- **Rationale**: one atomic statement; the composite primary key settles concurrent calls and the first `created_at`
  stays (rule VII).
- **Alternatives**: `save()` reads before writing and loses the race with a constraint violation.

## R2 — Idempotent delete
- **Decision**: one `DELETE` by composite id in a `@Modifying` query; 0 or 1 rows are both fine.
- **Alternatives**: `deleteById` loads the entity first and can fail if a concurrent call deletes it in between.

## R3 — Keyset over follows
- **Decision**: `WHERE followee_id = ? AND (created_at, follower_id) < (?, ?) ORDER BY created_at DESC, follower_id DESC
  LIMIT limit + 1`, joined with `users`; the mirror query for following (D8). Row comparison matches the index of D7.
- **Alternatives**: OFFSET is forbidden (rule VI).

## R4 — Security
- `SecurityConfig` already does what is needed: `GET /users/**` is public, and every other method falls into
  `anyRequest().authenticated()`. No change; the ITs prove it.
- The actor is always `Viewer.userId()`. An empty one on a write throws `UnauthorizedException`, so it fails closed even
  if the filter chain were misconfigured.
