# HTTP contract: 002-profile-search

Source of truth: [`contracts/openapi.yaml`](../../../contracts/openapi.yaml). **No change in this feature**, so the
frontend types are not regenerated.

| Operation | Auth | 200 | Errors |
|---|---|---|---|
| `getMe` — `GET /users/me` | bearer | `UserProfile` | 401 |
| `updateMe` — `PATCH /users/me` | bearer | `UserProfile` | 400 (`errors[]`), 401 |
| `getUser` — `GET /users/{username}` | optional | `UserProfile` | 401, 404 |
| `searchUsers` — `GET /users?q=&cursor=&limit=` | optional | `UserPage` | 400, 401 |

What the contract leaves open is settled in [decisions.md](../decisions.md): order (D1), wildcards (D3), blank `q` (D4),
`null` fields (D6).
