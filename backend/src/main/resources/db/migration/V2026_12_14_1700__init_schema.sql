-- Initial schema for the MVP (RFC "Modelo de datos"). Reviewed line by line by the engineer (constitution, rule IV).
-- Never edit this file once merged to main: add a new timestamped migration instead (rule VIII).

CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE TABLE users (
    id            UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    username      VARCHAR(15)  NOT NULL,
    email         VARCHAR(254) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    display_name  VARCHAR(50)  NOT NULL,
    bio           VARCHAR(160) NOT NULL DEFAULT '',
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT users_username_format CHECK (username ~ '^[A-Za-z0-9_]{3,15}$')
);
-- Uniqueness is case-insensitive: "Mauro" and "mauro" are the same handle.
CREATE UNIQUE INDEX users_username_lower_uk ON users (lower(username));
CREATE UNIQUE INDEX users_email_lower_uk    ON users (lower(email));
-- Search by name or username with ILIKE '%q%' (RFC: trigram index).
CREATE INDEX users_username_trgm_idx     ON users USING gin (username gin_trgm_ops);
CREATE INDEX users_display_name_trgm_idx ON users USING gin (display_name gin_trgm_ops);

CREATE TABLE tweets (
    id         UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    author_id  UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    content    VARCHAR(280) NOT NULL,
    parent_id  UUID         REFERENCES tweets (id),
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    deleted_at TIMESTAMPTZ,
    CONSTRAINT tweets_content_length CHECK (char_length(btrim(content)) BETWEEN 1 AND 280)
);
-- Keyset pagination per author and for the fan-out-on-read timeline (rule VI).
CREATE INDEX tweets_author_created_idx ON tweets (author_id, created_at DESC, id DESC) WHERE deleted_at IS NULL;
CREATE INDEX tweets_parent_idx         ON tweets (parent_id) WHERE parent_id IS NOT NULL;

CREATE TABLE follows (
    follower_id UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    followee_id UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (follower_id, followee_id),
    CONSTRAINT follows_not_self CHECK (follower_id <> followee_id)
);
CREATE INDEX follows_followee_idx ON follows (followee_id, created_at DESC);

CREATE TABLE likes (
    user_id    UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    tweet_id   UUID        NOT NULL REFERENCES tweets (id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, tweet_id)
);
CREATE INDEX likes_tweet_idx ON likes (tweet_id);

CREATE TABLE refresh_tokens (
    id         UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id    UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash VARCHAR(64) NOT NULL UNIQUE,  -- SHA-256 hex of the opaque token; the raw token is never stored
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX refresh_tokens_user_idx ON refresh_tokens (user_id);
