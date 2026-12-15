# Data model — 001-auth

The initial schema (`V2026_12_14_1700__init_schema.sql`) already has `users` and `refresh_tokens`. This feature
maps them to JPA entities and adds one migration for refresh-token families (Q1, Q23). Reviewed line by line
(constitution IV, VIII).

## User — `users/domain/User` (table `users`, unchanged)

| Field | Column | Rules |
|---|---|---|
| id | `id UUID` PK | generated in the app with Hibernate `@UuidGenerator` (UUID v4); the DB default stays as a harmless fallback |
| username | `username VARCHAR(15)` | `^[A-Za-z0-9_]{3,15}$`; stored as typed; unique on `lower(username)` |
| email | `email VARCHAR(254)` | trimmed + lowercased before saving (Q7); unique on `lower(email)` |
| passwordHash | `password_hash VARCHAR(100)` | BCrypt; never serialised, never logged |
| displayName | `display_name VARCHAR(50)` | trimmed, 1–50 chars (Q7) |
| bio | `bio VARCHAR(160)` | `''` on register; edited by 002 |
| createdAt | `created_at TIMESTAMPTZ` | set from the injected `Clock` (X.4) |

- No Lombok on the entity (III). Factory `User.register(username, email, passwordHash, displayName, now)`
  applies the normalisation; there are no setters for email/password in this feature.
- Records crossing the module boundary (R1): `UserAccount(id, username, displayName)`,
  `UserCredentials(id, passwordHash)`.

## RefreshToken — `auth/domain/RefreshToken` (table `refresh_tokens`)

| Field | Column | Rules |
|---|---|---|
| id | `id UUID` PK | |
| userId | `user_id UUID` FK → users, cascade | plain UUID, no JPA relation across modules |
| familyId | `family_id UUID NOT NULL` **(new)** | new UUID on login/register; inherited on rotation |
| tokenHash | `token_hash VARCHAR(64) UNIQUE` | SHA-256 hex of the raw token (R4) |
| expiresAt | `expires_at TIMESTAMPTZ` | `now + REFRESH_TOKEN_TTL` (sliding, Q9) |
| revokedAt | `revoked_at TIMESTAMPTZ` | null while active |
| revokedReason | `revoked_reason VARCHAR(16)` **(new)** | `ROTATED`, `LOGOUT`, `REUSE`; null iff `revoked_at` null |
| createdAt | `created_at TIMESTAMPTZ` | |

`RevokedReason` is a Java enum mapped with `@Enumerated(STRING)`.

### State transitions

```
            login/register                    rotate (1 row updated)
   ∅ ─────────────────────────▶ ACTIVE ───────────────────────────▶ REVOKED(ROTATED)
                                  │  │                                   │
                       logout     │  │ expires_at ≤ now                  │ presented again
                                  ▼  ▼                                   ▼
                       REVOKED(LOGOUT)  EXPIRED (no write)   whole family ACTIVE ▶ REVOKED(REUSE), WARN
```

Presenting a token (refresh endpoint):

| Stored state | Result | Side effect | Log |
|---|---|---|---|
| not found | 401 | none | DEBUG at most |
| active, expired | 401 | none (WHERE excludes it) | DEBUG at most |
| active, valid | 200 | old → `ROTATED`, new token in same family | none |
| `ROTATED` | 401 | every active token of the family → `REUSE` | WARN `userId`, `familyId` |
| `LOGOUT` / `REUSE` | 401 | none | DEBUG at most |

Logout: every active token of the cookie's family → `LOGOUT`; 204 whatever the state (Q2).

## Migration — `V2026_12_14_2230__refresh_token_family.sql` (new)

- `ALTER TABLE refresh_tokens ADD COLUMN family_id UUID NOT NULL` (table is empty everywhere, R13).
- `ADD COLUMN revoked_reason VARCHAR(16)`.
- `ADD CONSTRAINT refresh_tokens_revoked_reason_values CHECK (revoked_reason IN ('ROTATED','LOGOUT','REUSE'))`.
- `ADD CONSTRAINT refresh_tokens_revoked_consistent CHECK ((revoked_at IS NULL) = (revoked_reason IS NULL))`
  (engineer, Q23).
- `CREATE INDEX refresh_tokens_family_idx ON refresh_tokens (family_id)`.

## Viewer — `shared/web/Viewer` (not stored)

`record Viewer(Optional<UUID> userId)`; `Viewer.anonymous()`. Derived per request from the access token (R6).
Services of other modules receive `Optional<UUID> viewerId`.
