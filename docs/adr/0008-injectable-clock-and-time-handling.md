# ADR-0008: Injectable `Clock` for token lifetimes; local-zone timestamps

- **Status:** Accepted (documented retrospectively); the storage zone is an open question
- **Date documented:** 2026-11-29
- **Implemented:** ≈ 2026-11-19
- **Decision origin:** The AI assistant proposed injecting a `java.time.Clock` so expiry can be tested, and chose `systemDefaultZone()` to preserve the existing behaviour. The author accepted and questions today whether UTC should have been used from the start.

## Context

Token expiry (a 7-day refresh token, a 15-minute access token) cannot be tested by waiting. Direct calls to `Instant.now()` and `LocalDateTime.now()` hide the clock as a dependency.

## Decision

- A `Clock` bean (`ClockConfig`, `Clock.systemDefaultZone()`) is injected into `AuthService` and `RefreshTokenService`, which use `Instant.now(clock)` and `LocalDateTime.now(clock)`.
- Tests import a `@TestConfiguration` that provides a `@Primary` `MutableClock` they can set or advance (`TokenExpirationTest`).
- Entities keep `LocalDateTime.now()` in `@PrePersist`/`@PreUpdate`, because those timestamps are audit data and no decision depends on them.
- Access-token expiry is tested by **issuing the token in the past**, because Spring's `JwtDecoder` reads the real system clock. The clock was **not** injected into the decoder: replacing its default validator chain with a timestamp-only validator would silently drop the type and certificate-thumbprint validations.
- Timestamps are stored in the server's local zone (`LocalDateTime`), not in UTC.

## Considered Options

| Option | Pros | Cons |
|---|---|---|
| Injected `Clock`, system zone (chosen) | Deterministic tests; same behaviour as before | Local-zone timestamps are ambiguous across zones and daylight-saving changes |
| Injected `Clock`, UTC | Unambiguous storage; the best practice | Also requires changing entity timestamps; a bigger change |
| Sleep or real waiting in tests *(retrospective)* | No production change | Slow and flaky |
| Inject the clock into the `JwtDecoder` | Time travel for access tokens too | Removes default validators unless they are rebuilt by hand |

## Consequences

### Positive

- Expiry rules (including the boundary one hour before and after the lifetime) are tested in milliseconds.
- The clock is injected explicitly, so time handling is visible in constructors.

### Negative

- Timestamps in the database depend on the server's zone. A move to UTC (`Instant`, or `Clock.systemUTC()` plus UTC columns) is a known follow-up. Viewing dates in a local zone remains possible through conversion at the presentation layer.
- Two clocks exist in the test setup (the injected one and the real one used by the decoder), which needs explanation for new readers.
