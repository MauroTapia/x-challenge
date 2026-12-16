-- 002-profile-search: keyset pagination of the user search, newest account first (constitution, rule VI; decision D2).
-- The trigram indexes find selective texts; this one serves the texts of 1 or 2 letters and the very common ones.
-- Reviewed line by line by the engineer (constitution, rule IV). Never edit this file once merged to main (rule VIII).

CREATE INDEX users_created_idx ON users (created_at DESC, id DESC);
