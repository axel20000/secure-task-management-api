# ADR-0005: Keep the revocation on reuse detection with `@Transactional(noRollbackFor)`

- **Status:** Accepted (documented retrospectively)
- **Date documented:** 2026-11-29
- **Implemented:** ≈ 2026-11-05
- **Decision origin:** The need was identified by the AI assistant while designing the flow, and the author implemented it. **No alternatives were discussed at the time.** The author later verified the behaviour by removing the annotation and observing the test fail.

## Context

When a revoked refresh token is presented (ADR-0004), the service must do two things in the same call: revoke every token of the user, and fail the request with `BadCredentialsException` (mapped to `401`).

By default, Spring's `@Transactional` rolls back on unchecked exceptions. `BadCredentialsException` is unchecked, so the transaction that revoked the tokens would be rolled back and the stolen token chain would stay valid.

## Decision

`RefreshTokenService.rotate` is annotated with `@Transactional(noRollbackFor = BadCredentialsException.class)`. The bulk revocation commits, and the exception still propagates to the client as a `401`.

A regression test (`RefreshTokenFlowTest.refresh_afterReuseDetected_newerTokenIsRevokedToo`) fails if the annotation is removed. This was checked by hand.

## Considered Options

*(identified retrospectively; they were not evaluated at the time)*

| Option | Pros | Cons |
|---|---|---|
| `noRollbackFor` on the method (chosen) | One annotation; the intent is visible next to the logic | The exception type decides the commit; other `BadCredentialsException` paths in the same method also commit (here they only read) |
| Revoke in a separate transaction (`REQUIRES_NEW`) in another bean | The revocation is committed independently of how the caller ends | Needs a second bean or method called through the Spring proxy (a call inside the same class bypasses the proxy); more code |
| Return a result object instead of throwing | No exception-driven rollback; explicit control flow | The caller must translate the result to `401`; departs from the exception-based style used in the rest of the code |

## Consequences

### Positive

- The security-critical side effect cannot be silently undone.
- The behaviour is documented in a code comment and protected by a test.

### Negative

- The correctness of the security response depends on a subtle transaction rule that a reader can miss; the test and comment are the safeguards.
- Any future change that throws another exception type after the revocation must be checked against the same rule.
