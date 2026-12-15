-- 001-auth: refresh-token families for rotation and reuse detection (research R5, R13; decisions Q1, Q23).
-- Reviewed line by line by the engineer (constitution, rule IV). Never edit this file once merged to main (rule VIII).

-- Every token belongs to the session (family) opened by a login or a register; rotation keeps the family.
-- No default: the table is empty in every environment, no auth code has shipped yet.
ALTER TABLE refresh_tokens ADD COLUMN family_id UUID NOT NULL;

-- Why the token was revoked: ROTATED (replaced by its successor), LOGOUT, REUSE (family revoked after theft).
ALTER TABLE refresh_tokens ADD COLUMN revoked_reason VARCHAR(16);

ALTER TABLE refresh_tokens
    ADD CONSTRAINT refresh_tokens_revoked_reason_values
        CHECK (revoked_reason IN ('ROTATED', 'LOGOUT', 'REUSE'));

-- A token is revoked with a reason or active without one, never half of each.
ALTER TABLE refresh_tokens
    ADD CONSTRAINT refresh_tokens_revoked_consistent
        CHECK ((revoked_at IS NULL) = (revoked_reason IS NULL));

-- Logout and reuse revoke a whole family in one UPDATE.
CREATE INDEX refresh_tokens_family_idx ON refresh_tokens (family_id);
