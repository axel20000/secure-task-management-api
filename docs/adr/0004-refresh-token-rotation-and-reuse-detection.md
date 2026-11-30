# ADR-0004: Single-use refresh token rotation with reuse detection

- **Status:** Accepted (documented retrospectively)
- **Date documented:** 2026-11-29
- **Implemented:** ≈ 2026-11-05
- **Decision origin:** Rotation with reuse detection was recommended by the AI assistant (with the note that it adds complexity) and accepted by the author. The choice to revoke **all** of a user's tokens, rather than only one token family, was kept because the project scope did not require more.

## Context

A refresh token is a long-lived credential. If one is stolen, the attacker can obtain access tokens for as long as it is valid. For clients that cannot keep a secret (single-page and mobile apps), RFC 9700 (OAuth 2.0 Security Best Current Practice) requires refresh tokens to be either sender-constrained or **rotated with replay detection**.

## Decision

`RefreshTokenService.rotate` implements these rules:

1. A refresh token is **single-use**. Presenting it revokes it (`revoked_at`) and issues a new one, together with a new access token.
2. The user's **role is read from the database again** on each rotation, so a role change applies at the next refresh.
3. Presenting a token that is **already revoked** is treated as replay (likely theft): all non-revoked tokens of that user are revoked with one bulk update, and the request fails with `401`.
4. An **expired** token fails with `401` and does not trigger the mass revocation.
5. Unknown tokens fail with the same generic `401`, so the response does not reveal whether a token ever existed.
6. `POST /auth/logout` revokes the presented token. It is idempotent and always answers `204`.
7. Each login creates its own token, so one user may be logged in on several devices.

## Considered Options

| Option | Pros | Cons |
|---|---|---|
| Rotation, revoke **all** user tokens on reuse (chosen) | Simple; a conservative response to suspected theft | Also ends the user's legitimate sessions on other devices |
| Rotation, revoke only the **token family** *(retrospective)* | Only the compromised login chain is closed | Needs a `family_id` column and more logic |
| No rotation, long-lived fixed refresh token *(retrospective)* | Simplest | A stolen token stays usable until expiry; no theft signal |
| Sender-constrained tokens (DPoP, mTLS) *(retrospective)* | Strongest binding | Needs client cooperation and infrastructure |

## Consequences

### Positive

- A replayed token is detected and the damage is contained.
- Behaviour follows a published recommendation (RFC 9700).
- Tests cover rotation, replay, expiry and logout (`RefreshTokenFlowTest`, `TokenExpirationTest`).

### Negative

- **Race condition:** two concurrent requests with the same valid token can both succeed, because there is no row lock or optimistic version.
- A legitimate client that loses the response of a refresh (network failure) and retries will trigger the replay response and lose all its sessions.
- There is no absolute session lifetime: refreshing can extend a session indefinitely.
- Multi-device behaviour (logins coexist; replay on one device ends all) has no automated test yet.
