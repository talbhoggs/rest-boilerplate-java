# Architecture and code review: template readiness

## Status (updated)

| Item | Status |
|---|---|
| 1, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 17 | Done |
| 2 | Code done: secrets are out of the code and tests use a random key. Still needs you to rotate the live key, because the old one is in git history. Steps: "Rotating the JWT key" in RUN_LOCALLY.md |
| 18 | Done except cleanup of the package layout (see 19) |
| 16 | Mostly done: database name, host, port and profile are configurable, and `maven.config` is no longer committed. The package name `com.gmail.dev.camper` and artifact name are still project-specific |
| 19, 20 | Not started |

The detailed findings below are the original review and have not been rewritten.

Written for: the project owner, deciding what to fix before using this repo as a template for new projects.

**Verdict:** The overall shape is a reasonable start. It has the right building blocks: layering, stateless JWT auth, Flyway, validation, a central exception handler and profile-based logging. It is not ready to be a template yet. A template copies its mistakes into every new project, and this one has security issues, error handling that returns the wrong status codes, no tests that run in CI, and project-specific values that each new project would have to undo.

This review is based on reading the code only. Nothing was built or run.

---

## Critical: fix before anyone copies this

### 1. Cascade on the roles relationship is unsafe
`User.roles` is `@ManyToMany(cascade = CascadeType.ALL)` in [User.java](../src/main/java/com/gmail/dev/camper/boilerplate/users/entity/User.java#L671). `ALL` includes `REMOVE`, so deleting a user would also try to delete the shared role rows (`ROLE_USER`, `ROLE_ADMIN`). No delete path exists today, so this is latent, but it will bite as soon as one is added. Remove the cascade.

### 2. Secrets are in source control
- The JWT signing key is hardcoded in [JwtUtils.java](../src/main/java/com/gmail/dev/camper/boilerplate/security/jwt/JwtUtils.java#L341). Anyone with the repo can mint valid tokens, and every project built from the template would share the same key.
- DB credentials are in `application.properties`, the Flyway plugin settings in `pom.xml`, and `docker-compose.yml`.

**Fix:** Move them to environment variables (for example `${JWT_SECRET}` and `${DB_PASSWORD}`) and provide a `.env.example` file.

### 3. Registration echoes the plaintext password
[UserServiceImpl.java](../src/main/java/com/gmail/dev/camper/boilerplate/users/service/impl/UserServiceImpl.java#L805) returns the input `UserDto` as `data`, which includes the password. Return a response DTO without the password.

### 4. `POST /api/user` is a public backdoor
It is open to anyone, takes the JPA entity directly, has no validation, and creates users with no roles. Delete it. The demo endpoints in `SecurityController` (`/open`, `/close`, `/basic`, `/special`) should also go before the template is reused.

### 5. The catch-all exception handler hides real errors
`handleGlobalException` in [GlobalExceptionHandler.java](../src/main/java/com/gmail/dev/camper/boilerplate/exceptions/GlobalExceptionHandler.java#L111):
- It never logs the exception, so production failures leave no trace.
- It sends `exception.getMessage()` to the client, which can expose SQL and internal details.
- It catches Spring's own exceptions, so an unknown URL (`NoResourceFoundException`), a wrong HTTP method and malformed JSON all come back as **500** instead of 404, 405 and 400.

---

## High: correctness and design

### 6. Client errors come back as 500
The code throws plain `RuntimeException` for "Username already taken", invalid roles and similar. A duplicate email or a race on a unique key also becomes a 500 via `DataIntegrityViolationException`.

**Fix:** Add custom exceptions (`ConflictException` → 409, `NotFoundException` → 404) and map them in the handler. Spring 6's `ProblemDetail` (RFC 7807) is a good standard error format for a template.

### 7. Wrong `AccessDeniedException` import
[GlobalExceptionHandler.java](../src/main/java/com/gmail/dev/camper/boilerplate/exceptions/GlobalExceptionHandler.java#L3) imports `java.nio.file.AccessDeniedException` instead of Spring Security's. Method-security denials therefore fall through to the 500 handler.

### 8. HTTP concerns leak into the service layer
`UserService` returns `ResponseEntity<HttpResponse>`. The service should return a domain object or DTO, and the controller should build the response.

### 9. JWT handling is static and hard to test
- `JwtUtils` is a static class, so config can't be injected and it can't be mocked in tests. Make it a `@Component` that reads the secret and expiry from `@ConfigurationProperties`.
- It rebuilds the key on every call, and the filter parses the token three times per request.
- If a token has no `roles` claim, the filter throws a `NullPointerException`.

### 10. Spring beans are created and then ignored
- `SecurityConfig` uses `new JwtAuthenticationEntryPoint()` and `new CustomAccessDeniedHandler()` even though both are `@Component`. Inject them instead.
- Both handlers use `new ObjectMapper()`, so their error output is not configured the same way as the rest of the app. Inject the application's `ObjectMapper`.
- `JwtAuthenticationFilter` as a `@Bean` is also registered as a plain servlet filter. Disable that with a `FilterRegistrationBean`, or stop making it a bean.

### 11. Two tools manage the schema
`spring.jpa.hibernate.ddl-auto=update` and Flyway both change the schema. Set `validate` so Flyway is the only thing that changes it.

### 12. Lombok `@Data` on JPA entities
`@Data` generates `equals` and `hashCode` over the lazy collection and the generated ID, and `toString` prints the password hash. Use `@Getter` and `@Setter`, and write `equals` and `hashCode` based on the ID.

### 13. `register` is not transactional
It checks for a duplicate and then inserts, with no `@Transactional`.

---

## Template readiness

### 14. No real tests
The only test is `contextLoads`, which needs a live MySQL instance, so it fails in CI. A template should ship with:
- Testcontainers for MySQL.
- `@WebMvcTest` tests for the controllers.
- An integration test covering register → login → call a protected endpoint.

### 15. `pom.xml` problems
- `spotless-maven-plugin` is declared as a **dependency** as well as a plugin, so it ends up on the runtime classpath. Remove the dependency entry.
- Spotless runs `apply` in the `compile` phase, so every build rewrites source files. CI should run `check` instead.
- JJWT versions don't match: `jjwt-jackson` is 0.12.6 while `jjwt-api` and `jjwt-impl` are 0.13.0. `jjwt-jackson` should also be `runtime` scope.
- `mysql-connector-j` pins a version that Spring Boot already manages, and should be `runtime` scope.
- `spring-boot-starter-jdbc` is redundant alongside the JPA starter.
- The metadata tags (`<name/>`, `<licenses>` and so on) are empty.

### 16. Too much is tied to this project
- The package is `com.gmail.dev.camper`, and the database name `myapp` is repeated in three places.
- `.mvn/maven.config` is committed with a personal repository path.
- `spring.profiles.active=dev` is hardcoded in the base properties.
- There are no `application-dev` or `application-prod` files.

### 17. Setup docs disagree
The README says Temurin 17.0.10 or 21. `setup.sh` uses Amazon Corretto 17.0.18. `pom.xml` targets Java 17.

### 18. Leftover code
- `RegistrationDto` is empty.
- `RoleService` and `UserServiceImpl.save` are unused.
- `getRoles()` assigns *every* role in the database, not the roles requested.
- `LoginDto` caps passwords at 15 characters, but registration allows 20, so some users can't log in. The message also says "between 3 and 20".

### 19. Package structure mixes styles
`AuthController` lives under `security/` but uses DTOs from `users/`. Pick one style. Organising by feature (`auth/`, `user/`, `common/exception`, `common/config`) and keeping it consistent is a reasonable choice.

### 20. Common template pieces are missing
- `/api/v1` versioning.
- Actuator health checks.
- OpenAPI/Swagger docs.
- CORS configuration.
- A Dockerfile for the app.
- A CI workflow.
- Rate limiting on login.
- A refresh-token approach.
- A stronger password policy (minimum is currently 3 characters).
- Parameterised logging (`log.info("Login {}", username)`) instead of string concatenation.
- Request IDs or MDC context in logs.

---

## Suggested order

1. Items 1–5 (security and error exposure).
2. Items 6, 7 and 14 (correct status codes, tests running in CI).
3. Items 8–13 (code quality).
4. Items 15–20 (template polish).
