-- 004-social: keyset indexes for the followers and following lists (constitution VI; decision D7).
-- To be reviewed line by line by the engineer (constitution, rule IV). Never edit once merged to main (rule VIII).
-- Indexes only: no column, key or constraint changes.

-- Followers of a user, newest first. Replaces follows_followee_idx, which lacked the tiebreak column.
CREATE INDEX follows_followers_keyset_idx ON follows (followee_id, created_at DESC, follower_id DESC);
DROP INDEX follows_followee_idx;

-- Users that a user follows, newest first. The primary key starts with follower_id but has no date.
CREATE INDEX follows_following_keyset_idx ON follows (follower_id, created_at DESC, followee_id DESC);
