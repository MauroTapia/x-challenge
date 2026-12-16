# Data model: Home timeline and demo seed

No new tables, columns, indexes or migrations.

## TimelineTweet (read model, not stored)

| Field | Source |
|---|---|
| `id`, `content`, `createdAt` | `tweets`, only rows with `deleted_at IS NULL` |
| `authorId`, `authorUsername`, `authorDisplayName` | `users` by `tweets.author_id` |
| `likeCount` | count of `likes` by `tweet_id` |
| `likedByMe` | a row in `likes` for the reader and the tweet |

**Who is included**: `author_id` is the reader or a `followee_id` of the reader in `follows`.

**Order and cursor**: `(created_at, id)` descending.

## Indexes used (existing)

| Index | For |
|---|---|
| `tweets_author_created_idx (author_id, created_at DESC, id DESC) WHERE deleted_at IS NULL` | tweets of each author |
| PK `follows (follower_id, followee_id)` | who the reader follows |
| `likes_tweet_idx (tweet_id)` | `likeCount` |
| PK `likes (user_id, tweet_id)` | `likedByMe` |

## Demo data (written by `scripts/seed.sql`)

| Table | Rows | Identity |
|---|---|---|
| `users` | 12, `<username>@example.com` | `5eed0000-0000-4000-8000-0000000000NN` |
| `tweets` | 48, 4 per user, spread over the last days | `5eed0000-0000-4000-9000-0000000000NN` |
| `follows` | each user follows several others | composite PK |
| `likes` | crossed by a fixed rule, nobody likes their own | composite PK |
