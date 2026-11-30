# Secure Task Management API: architecture overview

A simplified [arc42](https://arc42.org) description. Diagrams use Mermaid and render on GitHub (C4 notation for levels 1 and 2, a flowchart for level 3). The decisions with real trade-offs are recorded as ADRs in [`docs/adr/`](../adr/); the conventional ones are summarised in section 4. All of them were written **after** implementation (see section 10).

**Contents:** 1 Goals and scope · 2 Constraints · 3 Context · 4 Solution strategy · 5 Building blocks · 6 Runtime view · 7 Data model · 8 Quality and testing · 9 Risks and technical debt · 10 Decision records

---

## 1. Goals and scope

**Purpose.** A REST API for personal task management with authentication that does not depend on server-side sessions. It is a personal project to apply production-grade backend practices in Java and Spring Boot.

**In scope**

- User registration, login, token refresh and logout.
- Task CRUD, private to each user.
- An administrator-only endpoint that lists users.
- Consistent error responses (RFC 9457) and a layered automated test suite.

**Out of scope (today):** a first-party client, email verification, password reset, MFA, file attachments, multi-service deployment, production hosting.

**Quality goals** (in priority order)

| # | Goal | What it means here |
|---|---|---|
| 1 | Security | Short-lived access tokens, revocable refresh tokens with replay detection, hashed credentials, ownership enforced in queries |
| 2 | Testability | Security rules and time-dependent behaviour are verified automatically through the real request path |
| 3 | Simplicity | A conventional layered Spring Boot structure that a reviewer can follow quickly |
| 4 | Zero-setup runnability | A fresh clone runs the tests with no infrastructure; the application needs one local secret |

---

## 2. Constraints

| Constraint | Detail |
|---|---|
| Platform | Java 25 (LTS) and Spring Boot 4.1.1, which brings Spring Security 7 and Hibernate 7; Maven wrapper. Chosen as the latest stable versions; Boot 4 renamed several packages, so many older examples do not compile unchanged |
| Database | H2 in memory; schema owned by Flyway (section 4) |
| Secrets | Never committed; kept in a local ignored file (section 4) |
| Team | One author; one deployable unit |
| Standards followed | RFC 9457 (Problem Details), RFC 6750 (Bearer tokens), RFC 9700 (refresh-token rotation) |

---

## 3. Context (C4 level 1)

```mermaid
C4Context
    title System context: Secure Task Management API

    Person(user, "User", "Registers, logs in and manages their own tasks")
    Person(admin, "Administrator", "Lists registered users")
    System_Ext(client, "API client", "Single-page app, mobile app or script. No first-party client exists yet")
    System(api, "Secure Task Management API", "Authentication, task management and user administration over REST")

    Rel(user, client, "Uses")
    Rel(admin, client, "Uses")
    Rel(client, api, "Calls", "JSON over HTTP, Bearer JWT")
```

The API depends on no external system. Token issuance is done by the API itself ([ADR-0002](../adr/0002-in-application-token-issuance.md)); an identity provider could replace it later.

---

## 4. Solution strategy

Rows with an ADR link have a full record. The others are conventional choices, summarised here with their main trade-off.

| Topic | Approach | ADR |
|---|---|---|
| Authentication | Stateless JWT access tokens (HS256, 15 min), Spring Security resource server | [0001](../adr/0001-stateless-jwt-authentication.md), [0002](../adr/0002-in-application-token-issuance.md) |
| Sessions | Opaque refresh tokens, stored as SHA-256 hashes, single-use rotation with replay detection | [0003](../adr/0003-opaque-hashed-refresh-tokens.md), [0004](../adr/0004-refresh-token-rotation-and-reuse-detection.md), [0005](../adr/0005-transaction-semantics-for-reuse-detection.md) |
| Authorization | One role per user in a JWT claim; method security | [0006](../adr/0006-role-based-access-control.md) |
| Errors | RFC 9457 for controller and filter-chain errors | [0007](../adr/0007-rfc-9457-error-responses.md) |
| Time | Injected `Clock`; timestamps in the local zone | [0008](../adr/0008-injectable-clock-and-time-handling.md) |
| Structure | Layered monolith: controller → service → repository, DTOs at the edges, hand-written mapping (MapStruct deferred while DTOs are few). The usual Spring layout; alternatives such as package-by-feature or hexagonal were not evaluated. Services depend directly on Spring Data and JPA entities, so the domain is not isolated from the framework | none |
| Data isolation | The owner id comes from the token subject, never from the URL, and queries are scoped by owner (`findByIdAndUserId`). Another user's task and a missing task both give the same `404`; that is a consequence of the design, not a stated goal. It holds only while every new query is scoped | none |
| Input rules | Bean Validation on the DTOs, constraints on the entities and database constraints as the last line. Rules appear in several places and can drift, so tests probe the boundaries. Passwords are 8 to 36 characters so that typical UTF-8 stays within BCrypt's 72-byte limit. Emails are normalised in `UserService` and unique case-insensitively in the database | none |
| Passwords | BCrypt, Spring's default (strength 10). OWASP prefers Argon2id for new systems and no strong reason against it was recorded; `DelegatingPasswordEncoder` would be the migration path. Login does not hash for an unknown email, so timing can differ, and there is no lockout | none |
| Persistence | Flyway SQL migrations V1 to V6 (`db/migration/common`, `db/migration/{vendor}`, `db/dev` for seed data); Hibernate only validates. It replaced `ddl-auto=update`, which keeps no history. Liquibase was not discussed. The PostgreSQL variant of V3 has never been run | none |
| Database | H2 in memory for running and testing, chosen for speed of progress and zero setup. `@DataJpaTest` uses the application datasource (`replace = NONE`) so slices run on the Flyway schema; with the default embedded replacement every insert into `users` failed on the role `CHECK`, and the cause was not found. Differences from PostgreSQL are not exercised | none |
| Secrets | `src/main/resources/application.properties` holds no secret. `config/application.properties.example` is the template; `config/application.properties` is ignored by git and holds `app.jwt.secret`, which Spring Boot loads with precedence. A public, test-only secret in `src/test/resources/config/` lets `./mvnw test` run on a fresh clone. A missing secret stops the startup. A file was chosen over environment variables for speed; production should use the environment or a secret manager | none |
| Testing | Unit, repository slice and integration tests through the real security chain (section 8) | none |

---

## 5. Building blocks

### Containers (C4 level 2)

```mermaid
C4Container
    title Containers

    System_Ext(client, "API client", "SPA, mobile app or script")

    System_Boundary(sys, "Secure Task Management API") {
        Container(app, "API application", "Java 25, Spring Boot 4", "Single deployable JVM: REST endpoints, security, business rules; runs Flyway migrations at startup")
        ContainerDb(db, "Database", "H2, in memory", "users, tasks, refresh_tokens, flyway_schema_history. Erased on restart")
    }

    Rel(client, app, "Calls", "JSON over HTTP, Bearer JWT")
    Rel(app, db, "Reads and writes", "JDBC")
```

### Components of the API application (C4 level 3)

Drawn as a layered flowchart, because Mermaid's C4 layout crosses arrows over unrelated boxes at this level of detail. Arrows follow the direction of calls.

```mermaid
flowchart TB
    client(["<b>API client</b><br/>SPA, mobile app or script"])

    subgraph app["API application (Spring Boot)"]
        chain["<b>Security filter chain</b><br/>Validates the Bearer JWT, maps roles to authorities.<br/>Writes 401 and 403 as RFC 9457 (ProblemDetailSecurityHandler)"]

        subgraph web["Controllers (Spring MVC)"]
            taskCtl["<b>TaskController</b><br/>task CRUD"]
            adminCtl["<b>AdminUserController</b><br/>list users, ADMIN only"]
            authCtl["<b>AuthController</b><br/>register, login,<br/>refresh, logout"]
        end

        subgraph biz["Services"]
            taskSvc["<b>TaskService</b><br/>queries scoped<br/>to the owner"]
            userSvc["<b>UserService</b><br/>registration, email<br/>normalisation, hashing"]
            authSvc["<b>AuthService</b><br/>checks credentials,<br/>signs access tokens"]
            refreshSvc["<b>RefreshTokenService</b><br/>issue, rotate, revoke,<br/>detect replay"]
        end

        repos["<b>Repositories</b> (Spring Data JPA)<br/>User, Task, RefreshToken"]
    end

    db[("<b>Database</b><br/>H2, in memory")]

    client -->|"every request"| chain
    chain --> taskCtl
    chain --> adminCtl
    chain -->|"public routes"| authCtl
    taskCtl --> taskSvc
    adminCtl --> userSvc
    authCtl --> authSvc
    authCtl --> userSvc
    authSvc --> userSvc
    authSvc --> refreshSvc
    taskSvc --> repos
    userSvc --> repos
    refreshSvc --> repos
    repos -->|"JDBC"| db
```

Not drawn, to keep the arrows readable: `GlobalExceptionHandler` (`@RestControllerAdvice`) maps errors thrown by the controllers to RFC 9457, and a `Clock` bean is injected into `AuthService` and `RefreshTokenService`.

Package layout: `controller`, `service`, `repository`, `model`, `dto`, `exception`, `security`, `config`. Database scripts are in `src/main/resources/db/{migration,dev}`.

---

## 6. Runtime view

### 6.1 Login and an authenticated request

```mermaid
sequenceDiagram
    autonumber
    actor C as Client
    participant S as Security filter chain
    participant A as AuthController / AuthService
    participant T as TaskController / TaskService
    participant D as Database

    C->>S: POST /auth/login {email, password}
    S->>A: public route
    A->>D: find user by normalised email
    A->>A: BCrypt matches password
    A->>A: sign JWT (HS256, 15 min, sub = user id, roles)
    A->>D: insert refresh token (SHA-256 hash, expires in 7 days)
    A-->>C: 200 {token, refreshToken, expiresInMinutes}

    C->>S: GET /tasks (Authorization: Bearer token)
    alt token missing, invalid or expired
        S-->>C: 401 problem+json, WWW-Authenticate
    else token valid
        S->>T: authenticated, Jwt as principal
        T->>D: select tasks where user_id = sub
        T-->>C: 200 tasks
    end
```

### 6.2 Refresh with rotation and replay detection

```mermaid
sequenceDiagram
    autonumber
    actor C as Client
    participant R as RefreshTokenService
    participant D as Database

    C->>R: POST /auth/refresh {refreshToken}
    R->>D: find row by SHA-256(refreshToken)
    alt unknown token
        R-->>C: 401 (generic)
    else already revoked (replay)
        R->>D: revoke all active tokens of the user
        Note over R,D: the commit survives the exception (noRollbackFor)
        R-->>C: 401 (generic)
    else expired
        R-->>C: 401 (generic)
    else valid
        R->>D: mark presented token revoked
        R->>D: insert new token (hash)
        R->>D: read the user's current role
        R-->>C: 200 new access token + new refresh token
    end
```

---

## 7. Data model

Schema owned by Flyway migrations V1 to V6. `flyway_schema_history` is omitted.

```mermaid
erDiagram
    USERS ||--o{ TASKS : owns
    USERS ||--o{ REFRESH_TOKENS : holds

    USERS {
        bigint id PK
        varchar name
        varchar email UK "case-insensitive unique"
        varchar password "BCrypt hash"
        varchar role "USER or ADMIN (CHECK)"
        timestamp created_at
        timestamp updated_at
    }
    TASKS {
        bigint id PK
        varchar title
        varchar description
        boolean completed
        bigint user_id FK
        timestamp created_at
        timestamp updated_at
    }
    REFRESH_TOKENS {
        bigint id PK
        varchar token_hash UK "SHA-256, hex"
        bigint user_id FK "indexed"
        timestamp expires_at
        timestamp revoked_at "null while active"
        timestamp created_at
    }
```

Timestamps are stored in the server's local zone ([ADR-0008](../adr/0008-injectable-clock-and-time-handling.md)).

---

## 8. Quality and testing

The mix follows where the logic lives: only `UserService` has enough logic to isolate, and the rest is wiring that is better proven end to end.

| Level | Count | Focus |
|---|---|---|
| Unit (Mockito) | 4 | `UserService` rules |
| Repository slice (`@DataJpaTest`) | 9 | Queries, constraints, bulk revocation, on the Flyway schema |
| Integration (`@SpringBootTest` + MockMvc) | 35 | Login, registration, refresh flow, roles, 401/403 bodies, token expiry |

Practices:

- Tokens come from the real login endpoint, not from Spring's `jwt()` post-processor, which bypasses the converter; this way the converter and `@PreAuthorize` are exercised.
- Integration tests are not `@Transactional`: production code runs in its own transactions, and a shared one hides effects such as stale entities after bulk updates. Each test uses a random email, so tests share the database without cleanup.
- An injected `MutableClock` verifies refresh-token expiry at both sides of the boundary; access-token expiry is tested by issuing the token in the past.
- Test effectiveness was verified by hand with mutation checks (break, observe the failure, restore). No automated mutation tool is used.
- Tests run with a test-only secret and need no infrastructure: `./mvnw test`.

Not covered: concurrent refresh, multi-device behaviour, the PostgreSQL migration variant, load and performance.

---

## 9. Risks and technical debt

| Area | Item | Impact | Possible mitigation |
|---|---|---|---|
| Sessions | Two concurrent refreshes with the same token can both succeed (no row lock) | Token duplication, replay window | Pessimistic lock or version column |
| Sessions | No absolute session lifetime; expired and revoked rows are never deleted | Sessions can be extended indefinitely; table growth | Maximum session age; scheduled cleanup |
| Sessions | Replay on one device revokes all of the user's tokens; multi-device behaviour has no test | Legitimate sessions on other devices end | Token families (`family_id`); add the test |
| Abuse protection | No rate limiting or lockout on login, register or refresh | Brute force and enumeration are possible | Rate limiter (for example Bucket4j) or gateway rules |
| Observability | No structured logging, audit trail or metrics; SQL logging is on by default | Hard to investigate incidents | Logging with correlation ids, security audit events, Actuator |
| Tokens | No `iss` or `aud` claims or validation; HS256 secret with no rotation | Insufficient if several services or issuers appear | Add and validate claims; RS256 or an identity provider |
| Authorization | A role change applies up to 15 minutes later | Short privilege lag | Shorter lifetime or a check against the database for sensitive actions |
| Configuration | `db/dev` seed data is part of the default Flyway locations; H2 console is open in the default configuration | Dev data and console could reach production if not overridden | A production profile that overrides locations and disables the console |
| Data | Timestamps stored in the server's local zone | Ambiguity across zones and daylight saving | Store UTC |
| Data | H2 is used in tests instead of a production-like engine | Dialect differences are not caught | Test against the production engine (for example Testcontainers) |
| Credentials | Passwords of 3-byte scripts can exceed BCrypt's 72 bytes below 36 characters | Hashing error for some inputs | Byte-based rule, or Argon2id |
| API | `GET /admin/users` returns all users, unpaginated; task ids are sequential | Cost grows with data; id guessing mitigated only by scoped queries | `Pageable`; opaque ids if needed |
| API | No CORS configuration | A browser client on another origin would be blocked | Explicit CORS policy when a web client exists |

**Accepted trade-off.** `POST /auth/register` answers `409` for an email that is already registered, which reveals that the email exists. This favours usability during registration; login responses use one generic message for unknown email and wrong password.

---

## 10. Decision records

Eight decisions with real alternatives have their own ADR. Choices that follow the framework's conventions are summarised in section 4 instead of getting one each.

| ADR | Decision | Status |
|---|---|---|
| [0001](../adr/0001-stateless-jwt-authentication.md) | Stateless JWT access tokens (HS256) | Accepted |
| [0002](../adr/0002-in-application-token-issuance.md) | Issue tokens in the application, not in an identity provider | Accepted |
| [0003](../adr/0003-opaque-hashed-refresh-tokens.md) | Opaque refresh tokens stored as SHA-256 hashes | Accepted |
| [0004](../adr/0004-refresh-token-rotation-and-reuse-detection.md) | Single-use rotation with replay detection | Accepted |
| [0005](../adr/0005-transaction-semantics-for-reuse-detection.md) | `noRollbackFor` so the revocation survives the failure | Accepted |
| [0006](../adr/0006-role-based-access-control.md) | One role per user, method security, no role hierarchy | Accepted |
| [0007](../adr/0007-rfc-9457-error-responses.md) | RFC 9457 errors, including 401 and 403 | Accepted |
| [0008](../adr/0008-injectable-clock-and-time-handling.md) | Injectable `Clock`; local-zone timestamps | Accepted (storage zone open) |

**How they are kept.** An ADR is history and is not rewritten. If a decision changes, a new ADR is added and the old one's status becomes `Superseded by ADR-NNNN`. This overview is the living document and is updated with the system. Only factual errors are corrected in place.

**Written after the fact.** The decisions were reconstructed after implementation from the code, the commit history and the notes of the development sessions. Each ADR therefore has *Date documented*, *Implemented* (approximate) and *Decision origin*, and marks alternatives that were identified later (*retrospective*) as opposed to evaluated at the time.

**Use of an AI assistant.** The author used an AI assistant (Claude) as a tutor and reviewer. Where it explained the options or recommended one and the author evaluated and chose, the ADR says so. The code was typed and run by the author, and the behaviour described here was checked against the running application and its tests.
