# Contract changes — 004-social

One additive change, in its own `feat(api)` commit before any code (D2): `'400': ValidationError` on `getFollowers`,
`getFollowing` (invalid `limit` or `cursor`), `like` and `unlike` (id that is not a UUID). Paths, schemas and the rest of
the responses stay as they are.

`frontend/src/api/schema.d.ts` must be regenerated with `npm run gen:api`; left out of this branch on purpose (D2).
