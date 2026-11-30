# ADR-0007: RFC 9457 Problem Details for every error, including 401 and 403

- **Status:** Accepted (documented retrospectively)
- **Date documented:** 2026-11-29
- **Implemented:** ≈ 2026-11-03 (controller errors) and ≈ 2026-11-19 (security errors)
- **Decision origin:** The author wanted consistent, standard error bodies. For 401/403 the AI assistant presented two options (leave Spring's default empty-body responses, or implement custom handlers); the author chose the custom handlers so that every response has the same structure. The author considers this the hardest part of the project, together with the tests.

## Context

Clients need a predictable error format. Spring Framework supports RFC 9457 through `ProblemDetail`. Errors raised in controllers are handled by `@RestControllerAdvice`, but **401 and 403 are produced by the security filter chain before the request reaches the `DispatcherServlet`**, so `@ControllerAdvice` never sees them. Spring Security has no built-in Problem Details support for them.

## Decision

- All handled errors are returned as `application/problem+json` (`type`, `title`, `status`, `detail`, `instance`).
- `GlobalExceptionHandler` extends `ResponseEntityExceptionHandler`, so framework exceptions (for example an unreadable request body) also use Problem Details. Domain mappings: not found → 404, bad credentials → 401, email already registered → 409.
- Bean Validation failures return `400` with an `errors` array of `{field, message}` objects (the author chose the most standard shape over a map).
- `ProblemDetailSecurityHandler` implements `AuthenticationEntryPoint` (401) and `AccessDeniedHandler` (403). It **delegates to Spring's Bearer handlers first**, so the `WWW-Authenticate` header required by RFC 6750 (including `error="invalid_token"`) is preserved, and then writes the body.
- `/error` is public so framework error dispatches are not turned into 401.

## Considered Options

| Option | Pros | Cons |
|---|---|---|
| Problem Details everywhere (chosen) | One format for clients; standard media type | Extra handler class for the filter chain |
| Leave Spring's default 401/403 *(offered at the time)* | No code | Empty bodies, so clients see two different error shapes |
| Custom error JSON *(retrospective)* | Total freedom | Not a standard; every client must learn it |
| Community library (for example Zalando `problem-spring-web`) *(retrospective)* | Ready-made | Extra dependency; it solves the filter-chain case the same way |

## Consequences

### Positive

- Clients parse one error format; `SecurityErrorResponseTest` verifies status, media type, `WWW-Authenticate`, `title` and `instance` for 401 and 403.
- Security-sensitive messages stay generic (for example, an invalid token does not reveal why).

### Negative

- Two code paths produce errors (advice and filter-chain handler) and must be kept consistent by hand.
- Handler coverage depends on the exception types mapped; unmapped exceptions fall back to Spring's default 500.
