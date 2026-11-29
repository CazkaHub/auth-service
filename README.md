# CAZKA Auth Service (`auth-service`)

Layanan autentikasi akun dashboard CAZKA (`OWNER` dan `OPERATOR`), penerbitan JWT RS256, manajemen siklus hidup refresh token (hash server-side, atomic rotation, reuse detection, family revocation), serta pencatatan audit autentikasi.

## 1. Endpoints (`API-AUTH-01` .. `API-AUTH-04`)

| API ID | Method | Path | Akses | Deskripsi |
|---|---|---|---|---|
| `API-AUTH-01` | `POST` | `/api/v1/auth/login` | Public | Login username/password, menerbitkan access token (RS256) & refresh token. |
| `API-AUTH-02` | `POST` | `/api/v1/auth/refresh` | Public | Rotasi refresh token secara atomik dan menerbitkan access token + refresh token baru. |
| `API-AUTH-03` | `POST` | `/api/v1/auth/logout` | `OWNER`, `OPERATOR` | Mencabut token family server-side dan mencatat audit `LOGOUT`. |
| `API-AUTH-04` | `GET` | `/api/v1/auth/me` | `OWNER`, `OPERATOR` | Mengembalikan profil pengguna terautentikasi (`id`, `username`, `role`, `isActive`). |

## 2. Konfigurasi & Spring Cloud Config

Seluruh konfigurasi bersama dan spesifik service dikelola melalui repository `infrastructure` (Spring Cloud Config Server):
- Shared profiles: `postgres`, `jwt`, `observability`
- Service-specific config: `infrastructure/config/auth-service.yml`
- Port default: `8083` (`CAZKA_SERVER_PORT`)
- Bootstrap env vars:
  - `CAZKA_CONFIG_SERVER_URI` (default `http://localhost:8888`)
  - `CAZKA_CONFIG_FAIL_FAST` (default `true`)

## 3. Manual Database Migration

Auth Service menggunakan database tunggal PostgreSQL 18 `cazka` dengan `spring.jpa.hibernate.ddl-auto: validate` (tanpa Flyway/Liquibase).
- Schema awal: `src/main/resources/db/manual/001__initial_auth_schema.sql`
- Template seed OWNER awal: `src/main/resources/db/manual/002__seed_initial_owner_template.sql`
- Catatan eksekusi: `src/main/resources/db/manual/MANUAL_MIGRATION_LOG.md`

## 4. Build, Format & Test

```bash
# Format kode (Google Java Format AOSP via Spotless)
./mvnw spotless:apply

# Verifikasi penuh (compile, test, package)
./mvnw clean verify
```

> Catatan: Integration test berbasis H2 PostgreSQL mode berjalan otomatis pada setiap build. Test berbasis Testcontainers PostgreSQL 18 berjalan otomatis ketika Docker daemon tersedia (`disabledWithoutDocker = true`).
