# Data model: 002-profile-search

No new table or column.

## Tables

| Table | Owner | Use here |
|---|---|---|
| `users` | `users` | read; `display_name` and `bio` updated |
| `follows` | `social` | `SELECT`: counts and `followedByMe` |
| `tweets` | `tweets` | `SELECT`: count where `deleted_at IS NULL` |

## Migration

`V2026_12_16_0845__users_created_at_index.sql`: `CREATE INDEX users_created_idx ON users (created_at DESC, id DESC)`.

## `UserProfile` (read model, not stored)

| Field | Source |
|---|---|
| `id`, `username`, `displayName`, `bio`, `createdAt` | `users` |
| `followersCount` | `follows` where `followee_id` = user |
| `followingCount` | `follows` where `follower_id` = user |
| `tweetsCount` | `tweets` where `author_id` = user and not deleted (D11) |
| `followedByMe` | exists `follows` (viewer → user); false without a viewer |

## Validation

| Input | Rule |
|---|---|
| `UpdateProfileRequest.displayName` | optional; trimmed; 1–50 code points; no NUL |
| `UpdateProfileRequest.bio` | optional; trimmed; 0–160 code points; no NUL |
| `UpdateProfileRequest` | at least one of them not null (D5, D6) |
| `SearchUsers.q` | required; not blank; at most 50 code points; no NUL; trimmed |
| `SearchUsers.limit` | 1–50, 20 by default (`PageLimit`) |
| `SearchUsers.cursor` | from `CursorCodec`, otherwise 400 |
