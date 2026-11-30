# Secure Task Management API

A REST API for personal task management, built with Java 25 and Spring Boot 4.
I developed this project to have a shareable evidence of my development skills in Spring.

## Features

- Task CRUD, scoped to the authenticated user (the user id is taken from the JWT, never from the URL)
- Registration and login with BCrypt-hashed passwords
- JWT access tokens (15 min) plus opaque refresh tokens (7 days) with single-use rotation and reuse detection
- Roles `USER` and `ADMIN`; `GET /admin/users` is admin-only
- Every error, including 401 and 403 produced by the security filter chain, is returned as an RFC 9457 Problem Details body (`application/problem+json`)
- Versioned schema with Flyway; Hibernate only validates it
- 48 automated tests: unit, repository slice and integration

## Stack and where to find it

| Area | Technology | Where |
|---|---|---|
| Web | Spring Web MVC, `@RestControllerAdvice` | `controller/`, `exception/GlobalExceptionHandler` |
| Security | Spring Security 7, OAuth2 Resource Server, method security (`@PreAuthorize`) | `security/SecurityConfig`, `security/ProblemDetailSecurityHandler` |
| Persistence | Spring Data JPA, Hibernate (`ddl-auto=validate`) | `model/`, `repository/` |
| Validation | Bean Validation (`@Valid` on request DTOs) | `dto/`, controllers |
| Migrations | Flyway, one folder per database vendor, dev-only seed data | `src/main/resources/db/` |
| Database | H2, in memory (console at `/h2-console`) | `application.properties` |
| Time | Injectable `java.time.Clock`, so token expiry can be tested | `config/ClockConfig` |
| Tests | JUnit 5, Mockito, AssertJ, MockMvc, `@DataJpaTest` | `src/test/` |
| Build | Maven (wrapper included), JDK 25 (`mise.toml`) | `pom.xml` |

Versions of Spring Security and Hibernate come from the Spring Boot 4.1.1 dependency management.

## API

| Method | Path | Auth | Description |
|---|---|---|---|
| POST | `/auth/register` | public | Create a user (201) |
| POST | `/auth/login` | public | Returns an access token and a refresh token |
| POST | `/auth/refresh` | refresh token | Rotates the refresh token, returns a new pair |
| POST | `/auth/logout` | refresh token | Revokes the refresh token (204, idempotent) |
| GET, POST | `/tasks` | Bearer | List / create your tasks |
| GET, PUT, DELETE | `/tasks/{taskId}` | Bearer | Read / update / delete one of your tasks |
| GET | `/admin/users` | Bearer, `ADMIN` | List all users |

`/auth/refresh` and `/auth/logout` are public because the credential is the refresh token itself: the access token may already be expired when they are called.

## How authentication works

1. `login` checks the BCrypt hash and returns a signed JWT (`sub` = user id, `roles` claim) and a random 256-bit refresh token.
2. Only the SHA-256 hash of the refresh token is stored (`refresh_tokens` table), so a leaked table contains no usable tokens.
3. `refresh` is single-use: the presented token is revoked and a new pair is issued. The role is read from the database again, so a role change applies at the next refresh.
4. Presenting an already-revoked token is treated as a sign of theft (reuse detection, as recommended in RFC 9700) and all of that user's refresh tokens are revoked.
5. Each login creates its own refresh token, so one user can be logged in on several devices at once.
6. Invalid or missing access tokens get a 401 with a `WWW-Authenticate` header (RFC 6750); a valid token without the required role gets a 403.

## Running it

Requirements: JDK 25.

```bash
cp config/application.properties.example config/application.properties
# edit config/application.properties and set app.jwt.secret (openssl rand -base64 32)
./mvnw spring-boot:run
```

`config/application.properties` is ignored by git and holds the JWT signing secret. Without it the application refuses to start.

```bash
curl -X POST localhost:8080/auth/register -H 'Content-Type: application/json' \
  -d '{"name":"Ana","email":"ana@example.com","password":"a-long-password"}'
curl -X POST localhost:8080/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"ana@example.com","password":"a-long-password"}'
```

Development seed users (in-memory database only, with the `ADMIN` role):
`admin1@example.com` / `admin1-password` and `admin2@example.com` / `admin2-password`.

## Tests

```bash
./mvnw test
```

No setup is needed: the tests use their own test-only secret.

| Level | Count | Tooling |
|---|---|---|
| Unit | 4 | Mockito, no Spring context |
| Repository slice | 9 | `@DataJpaTest` on the Flyway-migrated schema |
| Integration | 35 | `@SpringBootTest` and MockMvc through the real security filter chain |

I checked that the tests can fail by hand: break the code on purpose, confirm a test goes red, restore it.
Token expiry is tested with an injected `Clock`. Refresh-token lifetime is tested by advancing a mutable clock; access-token expiry is tested by issuing the token in the past, because Spring's decoder reads the system clock.

## Design decisions

Diagrams, runtime flows, risks and the decision records are in the [architecture overview](docs/architecture/README.md).

- Token issuing is implemented in the application on purpose, to show how it works. In production it would normally be delegated to an identity provider (for example Keycloak) and the API would only validate tokens.
- Refresh tokens are opaque rather than JWTs, so they can be revoked on the server.
- Passwords must have 8 to 36 characters and any character is allowed. The maximum keeps typical UTF-8 passwords within BCrypt's 72-byte input limit.
- Seed data lives in `db/dev`, separate from the schema migrations.

## What was hardest

Two things took most of the effort: writing the tests with the level of detail they have, and handling the API's error responses so that the ones produced outside the controllers (401 and 403 from the security filters) match the format the `@RestControllerAdvice` already returns.

## Known limitations

- Concurrent use of the same refresh token is not serialized (no row lock).
- Sessions have no absolute lifetime: refreshing can extend them indefinitely. Expired refresh-token rows are never cleaned up.
- Reuse detection revokes all of a user's refresh tokens, so it also ends the sessions on their other devices. Multi-device behaviour has no test yet.
- `db/dev` is part of the default Flyway locations; a production setup must override `spring.flyway.locations`.
- The PostgreSQL variant of migration V3 (case-insensitive unique email) is written but has not been run.
- Scripts with 3-byte characters (for example CJK) can exceed BCrypt's 72-byte limit before 36 characters.
- `GET /admin/users` is not paginated, and timestamps are stored in the server's local time zone.

## Possible next steps

- File attachments on tasks (PDF, JPG, GIF and others)
- Pagination of `GET /admin/users`
- Per-session token families and cleanup of expired tokens
