# Data model — 003-tweets

No migration: `V2026_12_14_1700__init_schema.sql` already has everything (D1).

## Tweet — `tweets/domain/Tweet` (table `tweets`, owned)

| Field | Column | Rules |
|---|---|---|
| id | `id UUID` PK | generated in the app with `@UuidGenerator` |
| authorId | `author_id UUID` FK → users | plain UUID, no JPA relation across modules; immutable |
| content | `content VARCHAR(280)` | trimmed, 1–280 code points (D4, D5); immutable |
| createdAt | `created_at TIMESTAMPTZ` | from `Clock`, truncated to microseconds (D10); immutable |
| deletedAt | `deleted_at TIMESTAMPTZ` | null while visible; set once |

`parent_id` is not mapped (D12): inserts leave it null.

### State transitions

`VISIBLE ── delete by its author ──▶ DELETED` (final; deleting again changes nothing, D2).

| `DELETE` by | visible | deleted | never existed |
|---|---|---|---|
| its author | 204, sets `deleted_at` | 204, no change | 404 |
| another user | 403 | 404 (D3) | 404 |
| anonymous | 401 | 401 | 401 |

## TweetView — `tweets/application/TweetView` (read model, not stored)

`id`, author (`id`, `username`, `displayName`), `content`, `createdAt`, `likeCount`, `likedByMe`. Built from one query on
`tweets`, `users` and `likes`, only for tweets with `deleted_at IS NULL`.
