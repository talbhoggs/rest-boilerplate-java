# End-to-end request flow

Spring Boot REST app with stateless JWT auth, JPA/MySQL and Flyway.

## Architecture overview

```mermaid
flowchart LR
    C[Client] --> F1[JwtAuthenticationFilter]
    F1 --> F2[AuthorizationFilter<br/>permitAll / authenticated]
    F2 -->|denied| EP[JwtAuthenticationEntryPoint 401<br/>CustomAccessDeniedHandler 403]
    F2 -->|allowed| D[DispatcherServlet]
    D --> AC[AuthController]
    D --> UC[UserController]
    D --> SC[SecurityController]
    AC --> US[UserServiceImpl]
    AC --> AM[AuthenticationManager]
    AM --> CUDS[CustomUserDetailsService]
    US --> R[(UserRepository / RoleRepository)]
    CUDS --> R
    UC --> R
    R --> DB[(MySQL)]
    D -.exception.-> GEH[GlobalExceptionHandler]
```

## 1. Startup wiring

- [SecurityConfig.java](../src/main/java/com/gmail/dev/camper/boilerplate/security/SecurityConfig.java) defines the `SecurityFilterChain`.
  - CSRF is off and sessions are `STATELESS`.
  - `POST /register`, `POST /api/user` and `/login` are `permitAll`. Everything else needs authentication.
  - `JwtAuthenticationFilter` is inserted before `UsernamePasswordAuthenticationFilter`.
  - Failures inside the filter chain go to `JwtAuthenticationEntryPoint` (401) and `CustomAccessDeniedHandler` (403). Both write JSON `ErrorResponse` bodies by hand.
- The `AuthenticationManager` is built from the shared `AuthenticationManagerBuilder`. It picks up `CustomUserDetailsService` and the `BCryptPasswordEncoder` bean automatically.
- Flyway runs [V1__init.sql](../src/main/resources/db/migration/V1__init.sql). It creates `user`, `role` and `user_roles`, and seeds `ROLE_ADMIN` and `ROLE_USER`.

## 2. Flow A: `POST /register` (public)

```mermaid
sequenceDiagram
    actor Client
    participant JF as JwtAuthenticationFilter
    participant AZ as AuthorizationFilter
    participant AC as AuthController
    participant US as UserServiceImpl
    participant UR as UserRepository
    participant RR as RoleRepository
    participant DB as MySQL
    participant GEH as GlobalExceptionHandler

    Client->>JF: POST /register {username, password, email}
    JF->>AZ: no Authorization header, pass through
    AZ->>AC: /register is permitAll
    AC->>AC: Jackson -> UserDto, @Valid
    alt validation fails
        AC-->>GEH: MethodArgumentNotValidException
        GEH-->>Client: 400 ErrorResponse (field map)
    else valid
        AC->>US: register(userDto)
        US->>UR: findByUsername
        UR->>DB: SELECT
        alt username exists
            US-->>GEH: RuntimeException "Username already taken"
            GEH-->>Client: 500 ErrorResponse
        else free
            US->>RR: findByName("ROLE_USER")
            US->>US: BCrypt encode, clear client roles, set default role
            US->>UR: save(user)
            UR->>DB: INSERT user + user_roles
            US-->>AC: 202 HttpResponse(data=userDto)
            AC-->>Client: 202 Accepted
        end
    end
```

Steps:

1. `JwtAuthenticationFilter` finds no `Authorization` header and does nothing. The authorization filter sees `/register` is `permitAll`.
2. [AuthController.register](../src/main/java/com/gmail/dev/camper/boilerplate/security/controller/AuthController.java#L262) receives the body as `UserDto`. `@Valid` checks username (3–20 characters), password (3–20) and a non-blank, well-formed email.
3. `UserServiceImpl.register` checks the username is free, hashes the password with BCrypt, discards any roles sent by the client (so users can't self-assign admin), and assigns `ROLE_USER`.
4. `userRepository.save` writes the user and the `user_roles` row (JPA `@ManyToMany`, eager fetch).
5. Response is 202 with `HttpResponse{timestamp, status, message, data=userDto}`. The `data` field is the input DTO, so the **plaintext password is echoed back**.

## 3. Flow B: `POST /login` (public)

```mermaid
sequenceDiagram
    actor Client
    participant AC as AuthController
    participant AM as AuthenticationManager
    participant DAO as DaoAuthenticationProvider
    participant CUDS as CustomUserDetailsService
    participant UR as UserRepository
    participant JU as JwtUtils
    participant GEH as GlobalExceptionHandler

    Client->>AC: POST /login {username, password}
    AC->>AC: @Valid LoginDto
    AC->>AM: authenticate(UsernamePasswordAuthenticationToken)
    AM->>DAO: authenticate
    DAO->>CUDS: loadUserByUsername
    CUDS->>UR: findByUsername
    UR-->>CUDS: User + roles
    CUDS-->>DAO: UserDetails (hashed password, authorities)
    DAO->>DAO: BCrypt matches?
    alt bad credentials / unknown user
        DAO-->>GEH: AuthenticationException
        GEH-->>Client: 401 ErrorResponse
    else ok
        DAO-->>AC: Authentication
        AC->>JU: generateToken(principal)
        JU-->>AC: HS256 JWT (sub, roles, exp = 15 min)
        AC-->>Client: 200 HttpResponse{accessToken}
    end
```

Notes:

- On success the controller also sets the authentication in `SecurityContextHolder`. That has no lasting effect, because the app is stateless.
- Auth failures here are thrown from inside the controller, so `GlobalExceptionHandler` handles them, not `JwtAuthenticationEntryPoint`.

## 4. Flow C: authenticated request (e.g. `GET /open`, `/close`)

```mermaid
sequenceDiagram
    actor Client
    participant JF as JwtAuthenticationFilter
    participant JU as JwtUtils
    participant SCtx as SecurityContext
    participant AZ as AuthorizationFilter
    participant EP as JwtAuthenticationEntryPoint
    participant SC as SecurityController

    Client->>JF: GET /open  Authorization: Bearer <jwt>
    JF->>JU: validateToken(jwt)  (signature + expiry)
    alt token valid
        JF->>JU: getClaims -> subject, roles
        JF->>SCtx: set Authentication(name, null, authorities)
    else missing / invalid / expired
        JF->>JF: leave context empty
    end
    JF->>AZ: continue chain
    alt authenticated
        AZ->>SC: dispatch
        SC-->>Client: 200 "OPEN"
    else not authenticated
        AZ->>EP: commence
        EP-->>Client: 401 ErrorResponse JSON
    end
```

- There is **no DB lookup per request**. Identity and roles come entirely from the token.
- If a method-level `@PreAuthorize` fails (`@EnableMethodSecurity` is on, though nothing uses it yet), the result is a 403 from `CustomAccessDeniedHandler`.

## 5. Flow D: `POST /api/user` (public, legacy)

[UserController.createUser](../src/main/java/com/gmail/dev/camper/boilerplate/users/controller/UserController.java#L547) takes the raw `User` entity with no validation or DTO. It hashes the password and saves the user with **no roles** and no email.

## 6. Error handling summary

```mermaid
flowchart TD
    E[Error occurs] --> Q{Where?}
    Q -->|In the filter chain, no/invalid token| A[JwtAuthenticationEntryPoint<br/>401 JSON]
    Q -->|In the filter chain, access denied| B[CustomAccessDeniedHandler<br/>403 JSON]
    Q -->|@Valid fails in controller| C[GlobalExceptionHandler<br/>400 + field map]
    Q -->|Auth failure in controller, login| D[GlobalExceptionHandler<br/>401]
    Q -->|Any other exception| F[GlobalExceptionHandler<br/>500]
```

| Where thrown | Handler | Result |
|---|---|---|
| In the filter chain (no or invalid token) | `JwtAuthenticationEntryPoint` | 401 JSON |
| In the filter chain (access denied) | `CustomAccessDeniedHandler` | 403 JSON |
| `@Valid` failure in a controller | `GlobalExceptionHandler` | 400 with field map |
| Auth failure inside a controller (login) | `GlobalExceptionHandler` | 401 |
| Any other exception, e.g. `Username already taken` | `GlobalExceptionHandler` | 500 |

## 7. Issues noticed

- **Plaintext password echoed.** `register` returns the `UserDto` including the password.
- **Hardcoded JWT secret** in [JwtUtils.java](../src/main/java/com/gmail/dev/camper/boilerplate/security/jwt/JwtUtils.java). It should come from config or an environment variable.
- **Duplicate username returns 500.** It should be a 409. The same goes for "No role found" and the other `RuntimeException`s.
- **Wrong exception import.** `GlobalExceptionHandler` imports `java.nio.file.AccessDeniedException` instead of Spring Security's, so that 403 handler never fires for security denials.
- **Filter registered twice.** `JwtAuthenticationFilter` is a `@Bean` filter, so Spring Boot also registers it as a servlet filter. `OncePerRequestFilter` prevents double execution, but it's untidy.
- **`UserServiceImpl.save` and `getRoles` look broken.** `getRoles` adds *all* roles in the DB regardless of what was requested. `save` isn't reachable from any endpoint.
- **`/api/user` bugs.** It is public and unvalidated. On a duplicate username it returns 400 with the message "User Created Successfully".
- **Login password limit.** `LoginDto` caps passwords at 15 characters, but registration allows 20, so some users can't log in. The error message also says "20".
- **Config.** `ddl-auto=update` is set alongside Flyway, which can cause schema drift. DB credentials are in `application.properties`.
