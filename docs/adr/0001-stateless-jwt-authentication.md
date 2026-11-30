# ADR-0001: Stateless authentication with short-lived JWT access tokens (HS256)

- **Status:** Accepted (documented retrospectively)
- **Date documented:** 2026-11-29
- **Implemented:** ≈ 2026-11-02 (JWT); access-token lifetime reduced from 60 to 15 minutes ≈ 2026-11-05
- **Decision origin:**
  - *JWT instead of server-side sessions:* the author's choice, because JWT is the most common approach for APIs consumed by other clients. Server-side sessions were **not** evaluated as an alternative at the time.
  - *HS256 instead of RS256:* the author asked why HS256 and the AI assistant explained the trade-off; the author accepted it.

## Context

The API is consumed by clients other than a server-rendered web app (single-page apps, mobile apps, scripts). It needs authentication that does not depend on server-side session storage and works with the `Authorization: Bearer` header.

## Decision

- Clients log in with email and password and receive a signed **JWT access token**.
- Spring Security runs as an **OAuth2 Resource Server** (`oauth2ResourceServer().jwt()`); the session policy is `STATELESS`; CSRF protection is disabled because the API uses a header token and no cookies.
- Tokens are signed with **HS256** (a shared secret of at least 256 bits). The same application issues and validates them.
- Claims: `sub` (user id), `iat`, `exp` and `roles`. The lifetime is **15 minutes** (`app.jwt.expiration-minutes`).
- Spring Boot has no property to configure an HS256 secret, so `SecurityConfig` defines a `JwtDecoder` (Nimbus, HS256) and a `JwtEncoder` explicitly. The decoder keeps Spring's default validators (type, timestamps with a 60-second skew, certificate thumbprint).
- Because an access token cannot be revoked before it expires, its lifetime is short, and long-lived sessions are carried by revocable refresh tokens (ADR-0003).

## Considered Options

| Option | Pros | Cons |
|---|---|---|
| JWT, HS256 (chosen) | One secret in configuration; fast; no key distribution; no database lookup per request | Anyone holding the secret can also **forge** tokens; no revocation before expiry |
| JWT, RS256 (asymmetric) | Verifiers only need the public key and cannot issue tokens; suited to several services or an external identity provider | Key pair generation, rotation and publication (JWKS); more moving parts for one service |
| Server-side sessions *(retrospective)* | Instant revocation; simple mental model | Needs session storage or sticky sessions; cookies bring CSRF concerns; less convenient for non-browser clients |
| Opaque access tokens with introspection *(retrospective)* | Revocable at any time | A lookup (or call to an introspection endpoint) on every request |

## Consequences

### Positive

- Horizontal scaling without shared session state; no database access to authenticate a request.
- Authorization data (`roles`) travels in the token.
- Standard Spring Security components do the validation.

### Negative

- A compromised secret allows forging tokens. The secret is kept out of the repository (see the secrets row in the [architecture overview](../architecture/README.md#4-solution-strategy)), but there is no rotation mechanism.
- A role change or account deletion takes effect only when the access token expires or is refreshed, up to 15 minutes later.
- Tokens carry no `iss` or `aud` claims and the decoder does not validate them; acceptable for a single service, but it would be required when several services or an external issuer are involved.
- If validation moves to separate services, the algorithm should change to RS256 (or tokens should come from an identity provider).
