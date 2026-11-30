# ADR-0002: Issue tokens inside the application instead of delegating to an identity provider

- **Status:** Accepted (documented retrospectively)
- **Date documented:** 2026-11-29
- **Implemented:** ≈ 2026-11-02 (login) and ≈ 2026-11-05 (refresh)
- **Decision origin:** The author's scope decision. The project is a personal project to apply production-grade backend practices in Java and Spring Boot. The existence of the external-IdP alternative was explained by the AI assistant during development; it was a deliberate decision **not** to adopt it here.

## Context

Spring Security is designed to **validate** tokens (resource server). Issuing them (login, refresh, token storage, key management) is normally the job of an authorization server or identity provider (IdP) such as Keycloak, Auth0, Okta, Amazon Cognito or Microsoft Entra ID.

The goal of the project is to show how authentication works end to end, including token issuance, rotation and revocation.

## Decision

The application issues its own tokens:

- `POST /auth/login`, `/auth/register`, `/auth/refresh` and `/auth/logout` are implemented in `AuthService` and `RefreshTokenService`.
- Access tokens are signed with a `JwtEncoder`; refresh tokens are stored in the database (ADR-0003, ADR-0004).
- Validation uses the standard resource-server path, so the application could switch to an external IdP by replacing the decoder configuration with an `issuer-uri`.

## Considered Options

| Option | Pros | Cons |
|---|---|---|
| Issue tokens in the application (chosen) | Demonstrates the full mechanism; no extra infrastructure; every rule is visible in the code | Security-critical code the team must own and maintain; no SSO, MFA, social login or account recovery |
| External IdP, API as resource server only | Industry-standard in larger organisations; offloads credentials, MFA and key rotation | Needs infrastructure (for example a Keycloak container) and configuration unrelated to the Spring code being demonstrated |
| Spring Authorization Server *(retrospective)* | Spring-native OAuth 2.1 / OIDC server | Considerably larger scope than this API |

## Consequences

### Positive

- The whole login, refresh, rotation and revocation flow is readable and tested in one codebase.
- The resource-server side stays standard, so the migration path to an IdP is short.

### Negative

- Hand-written token issuance is a liability in production; in a real system an IdP would normally be preferred.
- Missing features that an IdP provides: MFA, password reset, email verification, brute-force protection, token introspection, key rotation.
- This ADR should be superseded if the API moves to an external issuer.
