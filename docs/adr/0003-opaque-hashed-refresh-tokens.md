# ADR-0003: Opaque, server-side refresh tokens stored as SHA-256 hashes

- **Status:** Accepted (documented retrospectively)
- **Date documented:** 2026-11-29
- **Implemented:** ≈ 2026-11-05 (Flyway migration V4)
- **Decision origin:** Recommended by the AI assistant when the options were presented (opaque vs JWT, what to store, hash algorithm); the author accepted the recommendation. The author does not recall evaluating alternatives independently.

## Context

A 15-minute access token (ADR-0001) would force users to log in again too often. A longer-lived credential is needed to obtain new access tokens, and unlike the access token it must be **revocable** (logout, theft).

## Decision

- The refresh token is an **opaque** random value: 32 bytes (256 bits) from `SecureRandom`, encoded as base64url. It carries no claims.
- The server stores only its **SHA-256 hash** (hex, 64 characters) in the `refresh_tokens` table, with `user_id`, `expires_at`, `revoked_at` and `created_at`. The clear value is returned once and never stored.
- Lifetime: **7 days** (`app.refresh-token.expiration-days`).
- SHA-256 is enough, and BCrypt is not needed, because the input is random and long: a fast hash cannot be brute-forced the way a human-chosen password can. A deterministic hash also allows **lookup by hash**, which a salted password hash would not.
- Refresh and logout endpoints are public (`permitAll`) because the credential is the refresh token itself; the access token may already have expired.

## Considered Options

| Option | Pros | Cons |
|---|---|---|
| Opaque + hash in database (chosen) | Revocable at any time; a leaked table contains no usable tokens | One database lookup per refresh |
| Refresh token as JWT *(retrospective)* | Stateless; no storage | Cannot be revoked without a deny-list, which brings back the storage |
| Opaque, stored in clear *(retrospective)* | Simplest | A database leak exposes valid tokens |
| Hash with BCrypt/Argon2 *(retrospective)* | Slow hashes resist brute force | Pointless for 256-bit random input; not searchable by hash |

Spring does not provide a ready-made refresh-token component for an API with its own login, so this was implemented by hand.

## Consequences

### Positive

- Real logout and theft response are possible.
- A read-only database leak does not hand out sessions.
- A unique index on `token_hash` makes lookup fast and prevents duplicates.

### Negative

- Every refresh costs a database read and writes (revoke old, insert new).
- Expired and revoked rows are never deleted; a cleanup job would be needed.
- The token is returned in the JSON body. In a browser client, where it is stored (memory, `localStorage` or an `HttpOnly` cookie) becomes an additional design decision with XSS and CSRF implications.
