# Contract changes — 003-tweets

One commit, `feat(api)`, before any code (constitution I). Additive: no schema, path or existing status changes (D7).

| Operation | Added | When |
|---|---|---|
| `getUserTweets` | `400` → `ValidationError` | `cursor` not issued by the server, `limit` outside 1–50 or not a number |
| `getTweet` | `400` → `ValidationError` | `id` is not a UUID |
| `deleteTweet` | `400` → `ValidationError` | `id` is not a UUID |

**Pending outside this feature**: `frontend/src/api/schema.d.ts` must be regenerated with `npm run gen:api`; until then
`npm run check:api` fails in CI.
