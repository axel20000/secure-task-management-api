# ADR-0006: Role-based access control with one role per user and method security

- **Status:** Accepted (documented retrospectively)
- **Date documented:** 2026-11-29
- **Implemented:** ≈ 2026-11-05 to 2026-11-06
- **Decision origin:** The AI assistant listed the standard mechanisms and recommended a single `role` column carried as a JWT claim; the author accepted and chose method security. The assistant presented the single-column versus roles-table question and recommended the column, with the option to migrate to a table later. The author skipped `RoleHierarchy` deliberately.

## Context

The API needs two kinds of users: ordinary users, who manage their own tasks, and administrators, who can list all users (`GET /admin/users`).

## Decision

- **Model:** one `role` column on `users` (`USER` or `ADMIN`), stored as text (`@Enumerated(STRING)`), with a database `CHECK` constraint (Flyway V5). New users are `USER`.
- **Transport:** the role is a `roles` array claim in the access token, read from the database at login and on each refresh.
- **Mapping:** a `JwtAuthenticationConverter` maps the `roles` claim to `ROLE_*` authorities, so `hasRole('ADMIN')` equals `hasAuthority('ROLE_ADMIN')`. It is defined explicitly in `SecurityConfig`. The same mapping could be done with the Boot properties `authorities-claim-name` and `authority-prefix`; the explicit bean was kept on purpose and the alternative is documented in a code comment.
- **Enforcement:** `@EnableMethodSecurity` and `@PreAuthorize("hasRole('ADMIN')")` at class level on `AdminUserController`.
- **Not adopted:** `RoleHierarchy`. Only two roles exist, and no rule requires the `USER` role specifically (ordinary endpoints only require authentication), so inheritance would change nothing.

## Considered Options

| Option | Pros | Cons |
|---|---|---|
| Single `role` column (chosen) | Simplest; common with few roles; can migrate to a table later | One role per user; adding roles later needs a migration |
| Roles table (many-to-many) | Several roles per user; data-driven roles | More schema, joins and code than two roles justify |
| Role looked up in the database per request *(retrospective)* | Changes apply immediately | One query per request; removes the stateless benefit |
| URL rules in `authorizeHttpRequests` *(retrospective; listed at the time)* | All rules in one place | Rules sit far from the code they protect; they can drift from the routes |
| `RoleHierarchy` | `ADMIN` implies `USER` without repeating roles | Unneeded here |

`@PreAuthorize` was chosen because it keeps the rule beside the endpoint and is the common Spring Security mechanism for fine-grained authorization. URL rules and method annotations can coexist.

## Consequences

### Positive

- Small, readable authorization model, covered by `RoleAccessTest` (401 without token, 403 for `USER`, 200 for `ADMIN`).
- Authorization needs no database access per request.

### Negative

- A role change takes up to 15 minutes to apply (until the access token expires or is refreshed).
- Annotation-based rules are only enforced if `@EnableMethodSecurity` is present; without it they are silently ignored. A test guards the one protected controller.
- Moving to several roles per user or per-permission checks would need a schema and model change.
