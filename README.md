# CAZKA Auth Service (`auth-service`)

CAZKA Auth Service is a **Spring Boot 4.1** / **Java 25** microservice responsible for authenticating CAZKA dashboard accounts (`OWNER` and `OPERATOR`), issuing and validating **RS256 JWT** access tokens, managing server-side **refresh token lifecycles** (SHA-256 hash storage, atomic rotation, reuse detection, and token-family revocation), enforcing login rate limiting, serving authenticated user profiles, and recording authentication audit trails in `auth_audit_logs`.

> **Core Logic & Functional Baseline:** All business rules, API contracts (`API-AUTH-01` through `API-AUTH-04`), security invariants, and out-of-scope boundaries follow [`CAZKA_Auth_Service_PRD_v0.8.md`](./CAZKA_Auth_Service_PRD_v0.8.md). For the full as-built technical specification, see [`CAZKA_Auth_Service_Actual_Implementation_v1.0.md`](./CAZKA_Auth_Service_Actual_Implementation_v1.0.md).

---

## Tech Stack

- **Runtime:** Java 25 (Virtual Threads enabled)
- **Framework:** Spring Boot `4.1.1`, Spring Cloud Config Client (`2025.1.5`)
- **Database & Persistence:** PostgreSQL 18 (shared `cazka` database with logical table ownership), Spring Data JPA + Hibernate (`open-in-view: false`, `ddl-auto: validate`), manual SQL migrations
- **Security:** Spring Security, Argon2id password hashing (`BouncyCastle 1.80`), RS256 JWT (`Nimbus JOSE + JWT 10.0.2`), sliding-window login rate limiter
- **Observability:** Spring Boot Actuator, Micrometer + OTLP Metrics & OpenTelemetry Tracing, Logback + Logstash JSON Encoder (`8.1`) aligned with the CAZKA `infrastructure` observability standard
- **Code Formatting:** Spotless (`google-java-format` AOSP style)

---

## Architecture Overview

Auth Service follows a **Lightweight Hexagonal Architecture** organized **by feature** (`authentication`, `user`, `audit`, and `shared`):

| Package / Path | Responsibility |
|---|---|
| [`src/main/java/com/cazka/auth/authentication/`](./src/main/java/com/cazka/auth/authentication) | Inbound REST controller (`AuthController`), request/response DTO classes, authentication use cases (`LoginUserUseCase`, `RefreshAccessTokenUseCase`, `LogoutUserUseCase`, `GetCurrentUserUseCase`), domain models/exceptions, and outbound adapters (Argon2id, RS256 JWT, refresh token generator/persistence, login rate limiter). |
| [`src/main/java/com/cazka/auth/user/`](./src/main/java/com/cazka/auth/user) | Dashboard user domain model (`UserAccount`, `UserRole`) and JPA persistence adapter for the `users` table. |
| [`src/main/java/com/cazka/auth/audit/`](./src/main/java/com/cazka/auth/audit) | Authentication audit service (`AuthenticationAuditService`), domain event model, and JPA persistence adapter for `auth_audit_logs`. |
| [`src/main/java/com/cazka/auth/shared/config/`](./src/main/java/com/cazka/auth/shared/config) | Externalized properties (`AuthProperties`), stateless Spring Security configuration (`SecurityConfiguration`), and bearer token filter (`JwtAuthenticationFilter`). |
| [`src/main/java/com/cazka/auth/shared/observability/`](./src/main/java/com/cazka/auth/shared/observability) | HTTP request correlation & structured access logging (`AuthRequestLoggingFilter`) and custom Micrometer metrics (`AuthServiceMetrics`). |
| [`src/main/java/com/cazka/auth/shared/error/`](./src/main/java/com/cazka/auth/shared/error) | Centralized API error mapping (`GlobalExceptionHandler`) preserving the PRD response envelope. |
| [`src/main/resources/db/manual/`](./src/main/resources/db/manual) | Reviewed manual SQL migration scripts, initial `OWNER` seed template, and migration execution log. |

Domain packages (`*.domain`) remain completely decoupled from Spring, JPA, Servlet, and JWT libraries. All API request/response DTOs are standard Java classes (not Java `record`s) with credential-redacted `toString()` methods.

---

## API Endpoints (`API-AUTH-01` .. `API-AUTH-04`)

All endpoints are served under `/api/v1/auth` using `camelCase` JSON, ISO-8601 UTC timestamps, and `X-Request-Id` header propagation (returned in HTTP response headers without modifying the JSON response envelope).

| API ID | Method | Path | Access | Description |
|---|---|---|---|---|
| `API-AUTH-01` | `POST` | `/api/v1/auth/login` | Public | Validates dashboard `username`/`password`, verifies `is_active`, issues an RS256 access token and opaque refresh token, and records a `LOGIN` audit entry. |
| `API-AUTH-02` | `POST` | `/api/v1/auth/refresh` | Public | Atomically rotates a valid refresh token, detects token reuse (revoking the entire token family), and issues a new access token + refresh token pair. |
| `API-AUTH-03` | `POST` | `/api/v1/auth/logout` | `OWNER`, `OPERATOR` | Authenticates via `Authorization: Bearer <accessToken>`, verifies refresh token ownership, revokes the token family server-side, and records a `LOGOUT` audit entry. |
| `API-AUTH-04` | `GET` | `/api/v1/auth/me` | `OWNER`, `OPERATOR` | Returns the authenticated user's profile (`id`, `username`, `role`, `isActive`). |

### Standard Error Codes

| HTTP Status | Error Code | Condition |
|---:|---|---|
| `400` | `ERR_VALIDATION_FAILED` | Missing or invalid request payload / field validation error. |
| `401` | `ERR_INVALID_CREDENTIALS` | Invalid username or password (generic message; does not reveal whether a username exists). |
| `401` | `ERR_REFRESH_TOKEN_EXPIRED` | Refresh token missing, expired, revoked, reused, or associated with an inactive/missing user. |
| `401` | `ERR_UNAUTHORIZED` | Missing/invalid bearer access token or logout attempted with an unowned refresh token. |
| `401` | `ERR_TOKEN_EXPIRED` | Expired bearer access token. |
| `403` | `ERR_ACCOUNT_INACTIVE` | Account has `is_active = false`. |
| `403` | `ERR_FORBIDDEN` | Authenticated user lacks required role permissions. |
| `404` | `ERR_USER_NOT_FOUND` | Authenticated user referenced by a valid token no longer exists. |
| `429` | `ERR_RATE_LIMIT_EXCEEDED` | Login rate limit exceeded (includes `Retry-After` response header). |

---

## Security Model

- **Password Hashing:** Argon2id (`salt-length: 16`, `hash-length: 32`, `parallelism: 1`, `memory-kb: 16384`, `iterations: 2` by default). Plaintext passwords are never persisted or logged.
- **Access Tokens:** Stateless RS256 JWTs signed with an RSA private key injected via Spring Cloud Config (`default TTL: 900s`). Claims include `sub`, `iss`, `iat`, `exp`, `jti`, `username`, and `role`.
- **Refresh Tokens:** 32-byte `SecureRandom` Base64URL opaque tokens (`default TTL: 604800s`), persisted exclusively as SHA-256 hex digests in `auth_refresh_tokens`.
  - Refresh operations lock the token row with `PESSIMISTIC_WRITE` for atomic one-time rotation.
  - Reusing an already rotated or revoked token triggers token-family revocation inside a `REQUIRES_NEW` transaction so the revocation commits even while returning `401 ERR_REFRESH_TOKEN_EXPIRED`.
- **Login Rate Limiting:** Configurable in-memory sliding-window limiter per client IP (`default: 10 attempts / 60s`). `X-Forwarded-For` is honored only when `cazka.auth.trust-forwarded-headers=true`.
- **Secret Protection:** Auth Service has no direct AWS Secrets Manager IAM permissions. Secrets (database credentials and RSA signing keys) are resolved server-side by the `infrastructure` Config Server and never written to Git, responses, or logs.

---

## Configuration & Spring Cloud Config Integration

Shared configuration profiles are managed centrally in the `infrastructure` repository (Spring Cloud Config Server) and imported at startup:

- **Active Profiles:** `postgres`, `jwt`, `observability`
  - `postgres` (`application-postgres.yml`) — PostgreSQL datasource URL/credentials, HikariCP pool settings, Hibernate `ddl-auto: validate`, `Asia/Jakarta` JDBC timezone.
  - `jwt` (`application-jwt.yml`) — RS256 issuer, access/refresh token TTLs, and RSA public/private key material.
  - `observability` (`application-observability.yml`) — Java virtual threads, Jackson UTC serialization, CloudWatch conventions, Actuator exposure, and Micrometer/OpenTelemetry OTLP export.
- **Service Bootstrap (`src/main/resources/application.yml`):** Configures port `8083`, application name `auth-service`, JSON logging toggle (`cazka.logging.json.enabled`), Config Server import URI, and fail-fast/timeout controls.

---

## Logging & Metrics (Observability)

Auth Service implements the **same observability standard** as the CAZKA `infrastructure` Config Server so logs, traces, and metrics are uniform across services.

### Toggle JSON vs. Plain Console Logging

Logback output format (`src/main/resources/logback-spring.xml`) is controlled by the `CAZKA_LOG_JSON_ENABLED` environment variable (`cazka.logging.json.enabled`, default `true`):

- `CAZKA_LOG_JSON_ENABLED=true` — Emits structured **UTC+7 (`Asia/Jakarta`)** JSON logs via `LogstashEncoder` containing `service: "auth-service"`, `environment`, and an allowlist of safe MDC correlation fields (`requestId`, `traceId`, `spanId`, `operation`, `clientApp`, `clientIp`, `httpMethod`, `httpPath`, `httpStatus`, `durationMs`, `outcome`, `errorCode`, `userId`, `deviceId`, `stationId`, `lockerId`, `sessionId`). Recommended for container and Amazon CloudWatch deployments.
- `CAZKA_LOG_JSON_ENABLED=false` — Emits human-readable Spring Boot console logs with UTC+7 (`Asia/Jakarta`) timestamps. Recommended for local development.

### Request Access Logging & Correlation

`AuthRequestLoggingFilter` runs at `Ordered.HIGHEST_PRECEDENCE + 10` (after Spring's observation filter populates `traceId`/`spanId` and before Spring Security):

- Reads or generates `X-Request-Id`, binds it to MDC (`requestId`), and echoes it in the `X-Request-Id` HTTP response header.
- Logs every non-actuator request (`INFO` for `2xx`/`3xx`, `WARN` for `4xx`, `ERROR` for `5xx`/exceptions) with method, path, normalized operation, client IP, status, outcome, and duration.
- Excludes `/actuator/**` and `/error` so container health probes do not pollute access logs or request metrics.
- Never logs request/response bodies, passwords, password hashes, access tokens, refresh tokens, signing keys, or `Authorization` headers.

### Application Operation Logs vs. Domain Audit Logs

Core use cases emit structured operational events (`USER_LOGIN`, `TOKEN_REFRESH`, `USER_LOGOUT`, `CURRENT_USER_LOOKUP`, `TOKEN_VALIDATE`) for troubleshooting and monitoring. Domain authentication audit records (`LOGIN`, `LOGOUT`) are persisted separately in `auth_audit_logs`; application logs never replace database audit records.

### Micrometer Metrics & OTLP Export

Alongside standard JVM and Spring Boot HTTP metrics (`http.server.requests`), Auth Service publishes custom Micrometer meters exposed at `/actuator/metrics` and exported via OTLP (`http://localhost:4318/v1/metrics` and `/v1/traces` via the `observability` profile) when enabled:

| Metric | Type | Tags | Description |
|---|---|---|---|
| `cazka.auth.requests` | Timer | `operation`, `method`, `status`, `outcome` | Count and latency of incoming HTTP requests served by Auth Service (excluding `/actuator/**`). |
| `cazka.auth.operations` | Timer | `operation`, `outcome`, `error_code` | Count and latency of core authentication use cases (`USER_LOGIN`, `TOKEN_REFRESH`, `USER_LOGOUT`, `CURRENT_USER_LOOKUP`). |
| `cazka.auth.refresh.reuse.detected` | Counter | — | Number of refresh token reuse detections that triggered token-family revocation. |
| `cazka.auth.rate_limit.rejected` | Counter | — | Number of login requests rejected due to rate-limit enforcement. |
| `cazka.auth.token.validation.rejected` | Counter | `error_code` | Number of bearer access tokens rejected during authentication (`ERR_TOKEN_EXPIRED`, `ERR_UNAUTHORIZED`). |

---

## Environment Variables

| Environment Variable | Required In Deployment | Default (Local) | Description |
|---|---|---|---|
| `CAZKA_SERVER_PORT` | No | `8083` | HTTP listen port for Auth Service. |
| `CAZKA_CONFIG_SERVER_URI` | Yes | `http://localhost:8888` | Base URI of the CAZKA Spring Cloud Config Server (`infrastructure`). |
| `CAZKA_CONFIG_FAIL_FAST` | No | `true` | Fails startup immediately if Config Server is unreachable. |
| `CAZKA_CONFIG_CONNECT_TIMEOUT_MS` | No | `2000` | HTTP connect timeout (ms) to Config Server. |
| `CAZKA_CONFIG_READ_TIMEOUT_MS` | No | `5000` | HTTP read timeout (ms) from Config Server. |
| `CAZKA_LOG_JSON_ENABLED` | No | `true` | Enables (`true`) or disables (`false`) Logback JSON console formatting. |
| `CAZKA_LOG_LEVEL_ROOT` | No | `INFO` | Fallback root logger level when not overridden by Config Server. |
| `CAZKA_LOG_LEVEL_APP` | No | `INFO` | Fallback `com.cazka` logger level when not overridden by Config Server. |

---

## Manual Database Migrations

Auth Service uses the shared PostgreSQL 18 `cazka` database with `spring.jpa.hibernate.ddl-auto: validate` and intentionally does **not** use Flyway, Liquibase, or automatic DDL.

- Initial schema: [`src/main/resources/db/manual/001__initial_auth_schema.sql`](./src/main/resources/db/manual/001__initial_auth_schema.sql)
- Initial `OWNER` seed template: [`src/main/resources/db/manual/002__seed_initial_owner_template.sql`](./src/main/resources/db/manual/002__seed_initial_owner_template.sql)
- Migration procedure: [`src/main/resources/db/manual/README.md`](./src/main/resources/db/manual/README.md)
- Execution record: [`src/main/resources/db/manual/MANUAL_MIGRATION_LOG.md`](./src/main/resources/db/manual/MANUAL_MIGRATION_LOG.md)

---

## Local Development & Verification

```bash
# Run locally with human-readable console logs (requires Config Server on localhost:8888)
CAZKA_LOG_JSON_ENABLED=false ./mvnw spring-boot:run

# Run full test suite
./mvnw test

# Verify or apply Spotless Java code formatting (Google Java Format AOSP)
./mvnw spotless:check
./mvnw spotless:apply

# Full build verification (format check, compile, test, package)
./mvnw clean verify
```

> **Note:** Integration tests run automatically against H2 in PostgreSQL compatibility mode using `001__initial_auth_schema.sql` and `ddl-auto: validate`. The Testcontainers PostgreSQL 18 schema validation test (`AuthPostgresTestcontainersTest`) runs automatically when a Docker daemon is available (`disabledWithoutDocker = true`).

Inspect health and readiness endpoints locally:

```bash
curl -s http://localhost:8083/actuator/health
curl -s http://localhost:8083/actuator/health/readiness
```

---

## Docker Build & Run

The [`Dockerfile`](./Dockerfile) uses a multi-stage build producing a layered Spring Boot JAR running on `eclipse-temurin:25-jre-alpine` as a non-root user (`cazka:10001`) with `-Duser.timezone=Asia/Jakarta` matching the `infrastructure` container standard.

```bash
# Build image
docker build -t cazka-auth-service:latest .

# Run container connected to Config Server
docker run -d --name cazka-auth-service -p 8083:8083 \
  -e CAZKA_CONFIG_SERVER_URI="http://cazka-config-server:8888" \
  -e CAZKA_CONFIG_FAIL_FAST="true" \
  -e CAZKA_LOG_JSON_ENABLED="true" \
  cazka-auth-service:latest
```
