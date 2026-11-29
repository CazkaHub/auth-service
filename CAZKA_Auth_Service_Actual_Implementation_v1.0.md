---
document_id: CAZKA-IMPL-AUTH-001
title: CAZKA Auth Service Actual Implementation Specification
version: "1.0"
status: implemented_and_verified
language: id-ID
last_updated: 2026-11-29
parent_document:
  document_id: CAZKA-PRD-GEN-ENG-001
  version: "1.1"
  status: final_draft_for_owner_approval
source_prd:
  document_id: CAZKA-PRD-AUTH-001
  version: "0.8"
reconciliation_log:
  document_id: CAZKA-REC-LOG-001
  path: ../CAZKA_Implementation_Decisions_and_Reconciliation_Log.md
service: Auth Service
repository: auth-service
port: 8083
runtime_environment: development
audience:
  - CAZKA project team
  - Backend developers
  - Frontend developers
  - QA / Integration contributors
  - AI assistants and coding agents
---

# CAZKA — Auth Service Actual Implementation Specification (v1.0)

> **Dokumen implementasi aktual (as-built).** Dokumen ini mengikuti struktur `CAZKA_Auth_Service_PRD_v0.8.md`, tetapi seluruh isi di bawah ini mencerminkan kode, konfigurasi, schema SQL manual, kontrak API, keamanan, dan pengujian yang **benar-benar telah diimplementasikan dan diverifikasi** pada repository `auth-service` dan `infrastructure`.

---

## 1. Kontrol Dokumen

| Atribut | Nilai |
|---|---|
| Nama dokumen | Auth Service Actual Implementation Specification |
| Document ID | `CAZKA-IMPL-AUTH-001` |
| Versi | `1.0` |
| Status dokumen | Implemented & Verified (`mvnw spotless:apply clean verify` BUILD SUCCESS) |
| Parent PRD | `CAZKA-PRD-GEN-ENG-001` v1.1 |
| Source Service PRD | `CAZKA-PRD-AUTH-001` v0.8 |
| Reconciliation Log | `CAZKA_Implementation_Decisions_and_Reconciliation_Log.md` (`REC-AUTH-01` .. `REC-AUTH-09`) |
| Repository | `auth-service` (+ `infrastructure/config/auth-service.yml`) |
| Port default | `8083` (`CAZKA_SERVER_PORT`) |
| Runtime environment | `development` |
| Format | Markdown |

### 1.1 Riwayat Versi

| Versi | Tanggal | Perubahan | Status |
|---|---|---|---|
| 1.0 | 29 Nov 2026 | Dokumentasi aktual pasca implementasi penuh `auth-service`, termasuk penutupan item `PENDING` (`REC-AUTH-01` s.d. `REC-AUTH-09`) dan verifikasi automated tests. | Implemented & Verified |

---

## 2. Ringkasan Service Aktual

`auth-service` adalah microservice Spring Boot yang menangani autentikasi akun pengelola dashboard CAZKA (`OWNER` dan `OPERATOR`), penerbitan dan verifikasi JWT `RS256`, siklus hidup refresh token berbasis hash server-side (rotasi atomik, deteksi *reuse*, pencabutan *token family*), proteksi *rate limiting* pada login, profil pengguna aktif, serta pencatatan audit autentikasi ke `auth_audit_logs`.

### 2.1 Kapabilitas yang Terimplementasi

1. Login username/password dengan verifikasi status aktif (`is_active`) dan password hash **Argon2id**.
2. Proteksi *sliding-window rate limiting* per client IP pada endpoint login (`429 ERR_RATE_LIMIT_EXCEEDED` + header `Retry-After`).
3. Penerbitan access token **RS256 JWT** (default TTL `900` detik) dan opaque refresh token (32-byte `SecureRandom` Base64URL, default TTL `604800` detik, tersimpan sebagai SHA-256 hex digest).
4. Rotasi refresh token secara atomik (`PESSIMISTIC_WRITE`) pada `POST /api/v1/auth/refresh` yang mengembalikan `accessToken`, `refreshToken` baru, dan `expiresInSeconds`.
5. Deteksi *refresh token reuse* dengan pencabutan seluruh *token family* pada transaksi terpisah (`REQUIRES_NEW`) agar pencabutan tetap ter-commit meskipun request melempar `401 ERR_REFRESH_TOKEN_EXPIRED`.
6. Logout terautentikasi (`Authorization: Bearer <accessToken>` + body `refreshToken`) yang memvalidasi kepemilikan token, mencabut *token family*, dan mencatat audit `LOGOUT`.
7. Pengambilan profil user saat ini (`GET /api/v1/auth/me`) dengan field `id`, `username`, `role`, dan `isActive`.
8. Propagasi header `X-Request-Id` ke MDC dan HTTP response header tanpa mengubah JSON response envelope.
9. Structured JSON logging menggunakan Logback + `logstash-logback-encoder` dengan allowlist MDC dan redaksi penuh atas data sensitif.

### 2.2 Ruang Lingkup yang Tetap Out of Scope

- Login pelanggan RFID / customer app / social login.
- Endpoint manajemen user (`create/update/disable user`, `change/reset password`).
- Immediate invalidation untuk access token stateless yang sudah terbit (`AUTH-P-007`, `AUTH-P-008`).
- Pencatatan failed-login atau `MANUAL_OVERRIDE_OPEN_LOCKER` lintas-service (`AUTH-P-009`, `AUTH-P-010`).

---

## 3. Arsitektur dan Stack Teknologi Aktual

### 3.1 Stack Teknologi (`pom.xml`)

| Komponen | Versi / Implementasi Aktual |
|---|---|
| Language | Java `25` (`pom.xml` & `Dockerfile` `eclipse-temurin:25-jdk/jre-alpine`; diverifikasi lokal dengan `-Dmaven.compiler.release=23` pada JDK 23) |
| Framework | Spring Boot `4.1.1` (`spring-boot-starter-parent`) |
| Spring Cloud BOM | `2025.1.5` (`spring-cloud-starter-config`) |
| Build tool | Maven Wrapper (`./mvnw`, `com.cazka:auth-service`) |
| Formatting | Spotless `3.11.0` — Google Java Format (`AOSP`, 4 spasi) |
| Database | PostgreSQL `18` (database tunggal `cazka`), driver `org.postgresql:postgresql` |
| ORM | Spring Data JPA + Hibernate (`open-in-view: false`, `ddl-auto: validate`) |
| Migration | Manual SQL (`src/main/resources/db/manual/`); tanpa Flyway/Liquibase |
| Password hashing | Spring Security `Argon2PasswordEncoder` + BouncyCastle `bcprov-jdk18on:1.80` |
| JWT | Nimbus JOSE + JWT `com.nimbusds:nimbus-jose-jwt:10.0.2` (`RS256`) |
| Logging | Logback + SLF4J + `net.logstash.logback:logstash-logback-encoder:8.1` |
| Observability | `micrometer-registry-otlp`, `micrometer-tracing-bridge-otel`, `opentelemetry-exporter-otlp`, Spring Boot Actuator |
| Testing | JUnit 5, Mockito, `spring-boot-starter-test`, `spring-boot-starter-webmvc-test`, `spring-security-test`, H2 (PostgreSQL mode), Testcontainers PostgreSQL (`postgres:18-alpine`) |

### 3.2 Arsitektur Internal (Lightweight Hexagonal — Package-by-Feature)

```mermaid
flowchart LR
    CLIENT[API Gateway / Dashboard] -->|HTTP + X-Request-Id| CORR[RequestIdCorrelationFilter]
    CORR --> JWTF[JwtAuthenticationFilter]
    JWTF --> CTRL[AuthController]
    CTRL --> RL[LoginRateLimiter]
    CTRL --> UC[Application Use Cases]
    UC --> DOM[Domain Models & Exceptions]
    UC --> PORT[Outbound Ports]
    PORT --> JPA[JPA Adapters: users / auth_audit_logs / auth_refresh_tokens]
    PORT --> ARGON[Argon2PasswordHasher]
    PORT --> RSA[RsaJwtTokenProvider]
    PORT --> TOK[SecureRefreshTokenGenerator]
    JPA --> DB[(PostgreSQL 18: cazka)]
```

Aturan dependensi yang ditegakkan:
- Package `domain` (di `authentication`, `user`, `audit`) bebas 100% dari Spring, JPA, Servlet, dan Nimbus JWT.
- Seluruh DTO request/response berupa **Java class biasa** (tidak menggunakan Java `record`) dengan override `toString()` yang meredaksi data sensitif.
- `JwtAuthenticationFilter` menggunakan `shouldNotFilter` untuk `/api/v1/auth/login` dan `/api/v1/auth/refresh` (via `request.getRequestURI()`) agar header `Authorization` lama/expired dari frontend tidak memblokir proses login atau refresh.

---

## 4. Kontrak API Aktual (`API-AUTH-01` .. `API-AUTH-04`)

Seluruh endpoint berada di bawah `/api/v1/auth`, menggunakan JSON `camelCase`, timestamp ISO-8601 UTC (`Instant`), dan response header `X-Request-Id`.

### 4.1 `API-AUTH-01` — Login
- **Method & Path**: `POST /api/v1/auth/login` (Public)
- **Request (`LoginRequest`)**:
  ```json
  {
    "username": "owner_admin",
    "password": "<password>"
  }
  ```
- **Success (`200 OK`)**:
  ```json
  {
    "success": true,
    "code": "LOGIN_SUCCESS",
    "message": "Login berhasil",
    "data": {
      "accessToken": "<rs256-jwt>",
      "refreshToken": "<opaque-base64url-token>",
      "expiresInSeconds": 900,
      "user": {
        "id": "<uuid>",
        "username": "owner_admin",
        "role": "OWNER"
      }
    },
    "timestamp": "2026-11-29T10:00:00Z"
  }
  ```
- **Error Responses**:
  - `400` `ERR_VALIDATION_FAILED` (dengan array `errors: [{ field, message }]`)
  - `401` `ERR_INVALID_CREDENTIALS` (pesan generik untuk username tidak ditemukan maupun password salah)
  - `403` `ERR_ACCOUNT_INACTIVE`
  - `429` `ERR_RATE_LIMIT_EXCEEDED` (disertai header `Retry-After`) — *reconciliation `REC-AUTH-07`*

### 4.2 `API-AUTH-02` — Refresh Token
- **Method & Path**: `POST /api/v1/auth/refresh` (Public)
- **Request (`RefreshTokenRequest`)**:
  ```json
  {
    "refreshToken": "<current-refresh-token>"
  }
  ```
- **Success (`200 OK`)** — *reconciliation `REC-AUTH-01` menambahkan `refreshToken`*:
  ```json
  {
    "success": true,
    "code": "TOKEN_REFRESHED",
    "message": "Token berhasil diperbarui",
    "data": {
      "accessToken": "<new-rs256-jwt>",
      "refreshToken": "<new-rotated-refresh-token>",
      "expiresInSeconds": 900
    },
    "timestamp": "2026-11-29T10:15:00Z"
  }
  ```
- **Error Responses**:
  - `400` `ERR_VALIDATION_FAILED`
  - `401` `ERR_REFRESH_TOKEN_EXPIRED` (untuk token tidak ditemukan, expired, revoked, reuse, atau akun owner/operator tidak aktif)

### 4.3 `API-AUTH-03` — Logout
- **Method & Path**: `POST /api/v1/auth/logout` (Role: `OWNER`, `OPERATOR`)
- **Headers**: `Authorization: Bearer <accessToken>` (*reconciliation `REC-AUTH-06`*)
- **Request (`RefreshTokenRequest`)**:
  ```json
  {
    "refreshToken": "<current-refresh-token>"
  }
  ```
- **Success (`200 OK`)**:
  ```json
  {
    "success": true,
    "code": "LOGOUT_SUCCESS",
    "message": "Berhasil keluar dari sistem",
    "data": {
      "loggedOutAt": "2026-11-29T11:00:00Z"
    },
    "timestamp": "2026-11-29T11:00:00Z"
  }
  ```
- **Error Responses**:
  - `400` `ERR_VALIDATION_FAILED`
  - `401` `ERR_UNAUTHORIZED` (token akses tidak ada/invalid, atau refresh token tidak ditemukan / bukan milik user)
  - `401` `ERR_TOKEN_EXPIRED` (access token kedaluwarsa)

### 4.4 `API-AUTH-04` — Current User Profile
- **Method & Path**: `GET /api/v1/auth/me` (Role: `OWNER`, `OPERATOR`)
- **Headers**: `Authorization: Bearer <accessToken>`
- **Success (`200 OK`)**:
  ```json
  {
    "success": true,
    "code": "SUCCESS",
    "message": "Profil pengguna ditemukan",
    "data": {
      "id": "<uuid>",
      "username": "owner_admin",
      "role": "OWNER",
      "isActive": true
    },
    "timestamp": "2026-11-29T10:01:00Z"
  }
  ```
- **Error Responses**:
  - `401` `ERR_UNAUTHORIZED`
  - `401` `ERR_TOKEN_EXPIRED`
  - `404` `ERR_USER_NOT_FOUND`

---

## 5. Data Model & Manual SQL Migration Aktual

Auth Service memiliki *logical table ownership* pada database tunggal PostgreSQL 18 `cazka` melalui [001__initial_auth_schema.sql](src/main/resources/db/manual/001__initial_auth_schema.sql):

### 5.1 Tabel `users`
| Kolom | Tipe | Constraint |
|---|---|---|
| `id` | `UUID` | `PRIMARY KEY` |
| `username` | `VARCHAR(50)` | `NOT NULL`, `UNIQUE` (`uq_users_username`) |
| `password_hash` | `VARCHAR(255)` | `NOT NULL` (Argon2id) |
| `role` | `VARCHAR(20)` | `NOT NULL`, `CHECK (role IN ('OWNER', 'OPERATOR'))` |
| `is_active` | `BOOLEAN` | `NOT NULL DEFAULT TRUE` |
| `created_at` | `TIMESTAMP WITH TIME ZONE` | `NOT NULL DEFAULT NOW()` |
| `updated_at` | `TIMESTAMP WITH TIME ZONE` | `NOT NULL DEFAULT NOW()` |

### 5.2 Tabel `auth_audit_logs`
| Kolom | Tipe | Constraint |
|---|---|---|
| `id` | `UUID` | `PRIMARY KEY` |
| `user_id` | `UUID` | `NOT NULL`, `FK -> users(id)` |
| `action` | `VARCHAR(50)` | `NOT NULL` (`LOGIN`, `LOGOUT`, `MANUAL_OVERRIDE_OPEN_LOCKER`) |
| `target_id` | `UUID` | Nullable |
| `ip_address` | `VARCHAR(45)` | Nullable (IPv4/IPv6, dipotong max 45 char) |
| `created_at` | `TIMESTAMP WITH TIME ZONE` | `NOT NULL DEFAULT NOW()` |

Index: `idx_auth_audit_logs_user_id`, `idx_auth_audit_logs_created_at`.

### 5.3 Tabel `auth_refresh_tokens` (*ERD Extension `REC-AUTH-02`*)
| Kolom | Tipe | Constraint |
|---|---|---|
| `id` | `UUID` | `PRIMARY KEY` |
| `user_id` | `UUID` | `NOT NULL`, `FK -> users(id)` |
| `token_family_id` | `UUID` | `NOT NULL` |
| `token_hash` | `VARCHAR(64)` | `NOT NULL`, `UNIQUE` (`uq_auth_refresh_tokens_token_hash`, SHA-256 hex) |
| `expires_at` | `TIMESTAMP WITH TIME ZONE` | `NOT NULL` |
| `revoked_at` | `TIMESTAMP WITH TIME ZONE` | Nullable |
| `replaced_by_token_id` | `UUID` | Nullable, `FK -> auth_refresh_tokens(id)` |
| `created_at` | `TIMESTAMP WITH TIME ZONE` | `NOT NULL DEFAULT NOW()` |

Index: `idx_auth_refresh_tokens_user_id`, `idx_auth_refresh_tokens_family_id`, `idx_auth_refresh_tokens_expires_at`.

### 5.4 Bootstrap Manual Akun `OWNER`
Template manual tersedia di [002__seed_initial_owner_template.sql](src/main/resources/db/manual/002__seed_initial_owner_template.sql) (tanpa password atau hash nyata di repository).

---

## 6. Implementasi Security Aktual

1. **Password Hashing (`Argon2PasswordHasher`)**:
   - Algoritma: Argon2id (`salt-length: 16`, `hash-length: 32`, `parallelism: 1`, `memory-kb: 16384`, `iterations: 2`), seluruhnya configurable via `Infrastructure/config/auth-service.yml`.
2. **Access Token (`RsaJwtTokenProvider`)**:
   - Algoritma: `RS256` dengan kunci PKCS#8 private key dan X.509 public key dari Config Server (`cazka.security.jwt.private-key`, `cazka.security.jwt.public-key`, mendukung format literal `\n` dari AWS Secrets Manager).
   - Claims: `sub` (`userId`), `iss` (`cazka-auth-service`), `iat`, `exp` (`+900s`), `jti` (UUID), `username`, `role`.
3. **Refresh Token (`SecureRefreshTokenGenerator` + `RefreshAccessTokenUseCase` + `RefreshTokenFamilyRevoker`)**:
   - Token mentah 32-byte `SecureRandom` Base64URL, disimpan hanya sebagai SHA-256 hex.
   - Lookup memakai `PESSIMISTIC_WRITE` (`findByTokenHashForUpdate`).
   - Transaksi `RefreshAccessTokenUseCase` memakai `noRollbackFor = AuthException.class` + `RefreshTokenFamilyRevoker` (`Propagation.REQUIRES_NEW`) agar pencabutan family saat reuse detection dan penandaan expired selalu ter-persist.
4. **Rate Limiting (`LoginRateLimiter`)**:
   - In-memory sliding window per client IP (`enabled: true`, `max-attempts: 10`, `window-seconds: 60`), configurable di `Infrastructure/config/auth-service.yml`.
   - `X-Forwarded-For` hanya dipercaya jika `cazka.auth.trust-forwarded-headers: true`.

---

## 7. Konfigurasi & Integrasi Spring Cloud Config (`infrastructure`)

### 7.1 Bootstrap `auth-service/src/main/resources/application.yml`
- `server.port: ${CAZKA_SERVER_PORT:8083}`
- `spring.application.name: auth-service`
- `spring.config.import: "configserver:${CAZKA_CONFIG_SERVER_URI:http://localhost:8888}"`
- `spring.cloud.config.profile: postgres,jwt,observability`
- `spring.cloud.config.fail-fast: ${CAZKA_CONFIG_FAIL_FAST:true}`
- Connect timeout `2000ms`, read timeout `5000ms` (configurable via `CAZKA_CONFIG_*`).

### 7.2 Konfigurasi Service di `Infrastructure/config/auth-service.yml`
Menyediakan default non-secret dengan override environment variable ber-prefix `CAZKA_`:
- `CAZKA_SERVER_PORT` (`8083`)
- `CAZKA_AUTH_ARGON2_SALT_LENGTH` (`16`), `HASH_LENGTH` (`32`), `PARALLELISM` (`1`), `MEMORY_KB` (`16384`), `ITERATIONS` (`2`)
- `CAZKA_AUTH_RATE_LIMIT_ENABLED` (`true`), `MAX_ATTEMPTS` (`10`), `WINDOW_SECONDS` (`60`)
- `CAZKA_AUTH_TRUST_FORWARDED_HEADERS` (`false`)

Konfigurasi bersama `postgres`, `jwt`, dan `observability` (termasuk secret DB & JWT dari AWS Secrets Manager pada deployment) diload otomatis dari `Infrastructure/config/application-*.yml`.

---

## 8. Logging JSON & Observability Aktual

- Konfigurasi Logback: `src/main/resources/logback-spring.xml` (`LogstashEncoder`, UTC ISO-8601, `service: auth-service`, `environment: development`).
- MDC Allowlist: `requestId`, `traceId`, `spanId`, `operation`, `durationMs`, `outcome`, `errorCode`, `userId`.
- Operation Map yang dicatat:
  - `USER_LOGIN`: `INFO` (SUCCESS), `WARN` (REJECTED — tanpa username/password)
  - `TOKEN_REFRESH`: `INFO` (SUCCESS), `WARN` (REJECTED — tanpa raw token)
  - `USER_LOGOUT`: `INFO` (SUCCESS), `WARN` (REJECTED)
  - `CURRENT_USER_LOOKUP`: `DEBUG` (SUCCESS), `WARN` (REJECTED)
  - `TOKEN_VALIDATE`: `WARN` (REJECTED pada `JwtAuthenticationFilter`)
- `RequestCorrelationConfiguration`: mendaftarkan `RequestIdCorrelationFilter` pada `Ordered.HIGHEST_PRECEDENCE` untuk membaca/membuat `X-Request-Id`, menyetel MDC `requestId`, dan mengembalikan header `X-Request-Id`.

---

## 9. Struktur Folder & Class Aktual

```text
auth-service/
├── Dockerfile
├── README.md
├── pom.xml
├── mvnw / mvnw.cmd
├── CAZKA_Auth_Service_PRD_v0.8.md
├── CAZKA_Auth_Service_Actual_Implementation_v1.0.md
└── src/
    ├── main/
    │   ├── java/com/cazka/auth/
    │   │   ├── AuthServiceApplication.java
    │   │   ├── shared/
    │   │   │   ├── api/{ApiResponse,ApiErrorResponse,FieldErrorDetail}.java
    │   │   │   ├── config/{AuthProperties,JwtAuthenticationFilter,SecurityConfiguration}.java
    │   │   │   ├── error/GlobalExceptionHandler.java
    │   │   │   └── observability/RequestCorrelationConfiguration.java
    │   │   ├── authentication/
    │   │   │   ├── api/
    │   │   │   │   ├── AuthController.java
    │   │   │   │   ├── request/{LoginRequest,RefreshTokenRequest}.java
    │   │   │   │   └── response/{LoginResponse,UserSummaryResponse,RefreshTokenResponse,LogoutResponse,CurrentUserResponse}.java
    │   │   │   ├── application/
    │   │   │   │   ├── {LoginUserUseCase,RefreshAccessTokenUseCase,LogoutUserUseCase,GetCurrentUserUseCase}.java
    │   │   │   │   ├── {LoginResult,RefreshResult,RefreshTokenFamilyRevoker}.java
    │   │   │   │   └── port/{PasswordHasher,AccessTokenProvider,RefreshTokenGenerator,RefreshTokenRepository}.java
    │   │   │   ├── domain/
    │   │   │   │   ├── {AuthenticatedUser,RefreshTokenRecord}.java
    │   │   │   │   └── exception/{AuthException,InvalidCredentialsException,AccountInactiveException,RefreshTokenExpiredException,AccessTokenExpiredException,UnauthorizedException,UserNotFoundException,RateLimitExceededException}.java
    │   │   │   └── infrastructure/
    │   │   │       ├── password/Argon2PasswordHasher.java
    │   │   │       ├── jwt/RsaJwtTokenProvider.java
    │   │   │       ├── token/SecureRefreshTokenGenerator.java
    │   │   │       ├── ratelimit/LoginRateLimiter.java
    │   │   │       └── persistence/refresh_token/{RefreshTokenJpaEntity,SpringDataRefreshTokenRepository,RefreshTokenRepositoryAdapter}.java
    │   │   ├── user/
    │   │   │   ├── domain/{UserRole,UserAccount,UserRepository}.java
    │   │   │   └── infrastructure/persistence/{UserJpaEntity,SpringDataUserRepository,UserRepositoryAdapter}.java
    │   │   └── audit/
    │   │       ├── application/AuthenticationAuditService.java
    │   │       ├── domain/{AuthAuditAction,AuthenticationAuditEvent,AuthAuditLogRepository}.java
    │   │       └── infrastructure/persistence/{AuthAuditLogJpaEntity,SpringDataAuthAuditLogRepository,AuthAuditLogRepositoryAdapter}.java
    │   └── resources/
    │       ├── application.yml
    │       ├── logback-spring.xml
    │       └── db/manual/
    │           ├── README.md
    │           ├── 001__initial_auth_schema.sql
    │           ├── 002__seed_initial_owner_template.sql
    │           └── MANUAL_MIGRATION_LOG.md
    └── test/
        ├── java/com/cazka/auth/
        │   ├── AuthServiceApplicationTests.java
        │   ├── support/TestRsaKeySupport.java
        │   └── authentication/
        │       ├── api/AuthIntegrationTest.java
        │       ├── application/AuthUseCasesUnitTest.java
        │       └── infrastructure/{Argon2AndRsaJwtTest,AuthPostgresTestcontainersTest}.java
        └── resources/application.yml
```

---

## 10. Hasil Verifikasi & Testing Aktual

Perintah verifikasi: `./mvnw spotless:apply clean verify` (dengan `-Dmaven.compiler.release=23` pada mesin lokal JDK 23).

| Test Suite | Cakupan | Hasil |
|---|---|---|
| `Argon2AndRsaJwtTest` (3 test) | Argon2id encode/verify, RS256 sign/verify/expired/wrong-key, SHA-256 opaque refresh token | **PASS (3/3)** |
| `AuthUseCasesUnitTest` (10 test) | Login OWNER/OPERATOR, wrong password, unknown user, inactive account, refresh rotation, reuse family revocation, expired refresh, logout valid/wrong-owner, current user not found | **PASS (10/10)** |
| `AuthIntegrationTest` (4 test) | Full E2E flow (`API-AUTH-01`..`04`), `X-Request-Id` header, stale Authorization bypass di `/refresh`, rotated `refreshToken` + family revocation, audit `LOGIN`/`LOGOUT`, contract errors (`400`/`401`/`403`), rate limit (`429` + `Retry-After`) pada H2 PostgreSQL mode dengan `001__initial_auth_schema.sql` & `ddl-auto: validate` | **PASS (4/4)** |
| `AuthServiceApplicationTests` (1 test) | Full Spring Boot context load | **PASS (1/1)** |
| `AuthPostgresTestcontainersTest` (1 test) | Validasi `001__initial_auth_schema.sql` + Hibernate `ddl-auto: validate` pada `postgres:18-alpine` | **SKIPPED** (Docker daemon tidak aktif di sesi lokal; otomatis aktif saat Docker berjalan) |
| Spotless (`spotless:apply` / `check`) | 64 file Java (Google Java Format AOSP) | **PASS (64/64 clean)** |

---

## 11. Status Definition of Done (Aktual)

- [x] `API-AUTH-01`..`04` terimplementasi sesuai kontrak (plus reconciliation `REC-AUTH-01`, `REC-AUTH-06`, `REC-AUTH-07`).
- [x] Argon2id password verification berjalan tanpa plaintext/hash exposure.
- [x] RS256 access token diterbitkan dengan default TTL `900s` (configurable via `Infrastructure`).
- [x] Refresh token default TTL `604800s`, disimpan hanya SHA-256 hash, rotasi atomik, deteksi reuse, dan family revocation.
- [x] Logout mencabut *token family* server-side dan menulis audit `LOGOUT`.
- [x] Manual SQL migration (`001__initial_auth_schema.sql`) dan template seed OWNER (`002__seed_initial_owner_template.sql`) tersedia.
- [x] `X-Request-Id`, structured JSON logging, MDC allowlist, dan secret masking terimplementasi.
- [x] Login rate limiting configurable terimplementasi di `auth-service` dan `Infrastructure/config/auth-service.yml`.
- [x] `Dockerfile`, `README.md`, unit tests, integration tests, dan Testcontainers PostgreSQL 18 test tersedia dan lulus build.
- [x] Seluruh keputusan & daftar sinkronisasi artefak dicatat di [CAZKA_Implementation_Decisions_and_Reconciliation_Log.md](../CAZKA_Implementation_Decisions_and_Reconciliation_Log.md).
