# Data model — 004-social

Tables `follows` and `likes` exist since `V2026_12_14_1700__init_schema.sql`. No column or constraint changes; one
migration changes indexes (D7). Ids of users and tweets are plain UUIDs, never JPA relations across modules.

## Follow — `social/domain/Follow` (table `follows`)

| Field | Column | Rules |
|---|---|---|
| followerId | `follower_id UUID` FK → users, cascade | not null; part of the PK (`FollowId`) |
| followeeId | `followee_id UUID` FK → users, cascade | not null; part of the PK; differs from followerId (`follows_not_self`) |
| createdAt | `created_at TIMESTAMPTZ` | not null; from the injected `Clock`; never changes on a repeated follow |

## Like — `social/domain/Like` (table `likes`)

| Field | Column | Rules |
|---|---|---|
| userId | `user_id UUID` FK → users, cascade | not null; part of the PK (`LikeId`) |
| tweetId | `tweet_id UUID` FK → tweets, cascade | not null; part of the PK |
| createdAt | `created_at TIMESTAMPTZ` | not null; from the injected `Clock`; never changes on a repeated like |

Transitions: absent ⇄ present; each write is idempotent in both directions.

## Migration — `V2026_12_16_0845__follows_keyset_indexes.sql`

| Index | Columns | For |
|---|---|---|
| `follows_followers_keyset_idx` (replaces `follows_followee_idx`) | `followee_id, created_at DESC, follower_id DESC` | followers list |
| `follows_following_keyset_idx` | `follower_id, created_at DESC, followee_id DESC` | following list |

## Read from other modules

- `users` (id, username, display_name): join of the two lists, SELECT only.
- `tweets` (id, deleted_at): does the tweet exist and is it not deleted, SELECT only.
