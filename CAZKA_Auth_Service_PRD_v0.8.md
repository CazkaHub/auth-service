---
document_id: CAZKA-PRD-AUTH-001
title: CAZKA Auth Service Product Requirements Document
version: "0.8"
status: draft_for_review
language: id-ID
last_updated: 2026-11-22
parent_document:
  document_id: CAZKA-PRD-GEN-ENG-001
  version: "1.1"
  status: final_draft_for_owner_approval
service: Auth Service
audience:
  - CAZKA project team
  - Backend developers
  - Frontend developers
  - AI assistants and coding agents
---

# CAZKA — Auth Service PRD

> **Tujuan dokumen:** menjadi baseline kebutuhan dan kontrak kerja untuk implementasi Auth Service CAZKA. Dokumen ini merupakan turunan dari General & Engineering PRD CAZKA v1.1 (revisi repository/engineering) yang masih dalam review; keputusan produk v0.1 tetap menjadi baseline yang telah disetujui.

## Instruksi untuk AI dan Kontributor

1. General & Engineering PRD CAZKA v1.1 adalah parent document; bagian product/business rule yang sudah disetujui pada v0.1 tetap menjadi baseline dan memiliki prioritas lebih tinggi daripada asumsi atau saran implementasi.
2. API Auth yang saat ini didefinisikan adalah `API-AUTH-01` sampai `API-AUTH-04`. Jangan menambahkan endpoint baru tanpa persetujuan.
3. Pertahankan nama route, HTTP method, request, response envelope, field, dan error code yang sudah ada pada API Schema.
4. Gunakan `X-Request-Id` untuk tracing lintas service. Request ID diteruskan melalui HTTP header dan dikembalikan pada response header; jangan mengubah JSON response envelope hanya untuk menambah Request ID.
5. Gunakan `camelCase` pada JSON dan `snake_case` pada database.
6. Komunikasi waktu antarlayanan menggunakan ISO 8601 UTC. Konversi ke `Asia/Jakarta` dilakukan pada kebutuhan tampilan.
7. Nilai timeout dibaca dari configuration, bukan di-hardcode.
8. Jangan mencatat password, access token, refresh token, signing key, atau credential mentah ke application log.
9. Jangan menganggap mekanisme yang belum tercantum di API Schema/ERD sebagai keputusan. Tandai sebagai `PENDING` atau `PROPOSAL`.
10. Fitur yang berstatus `DROPPED / OUT OF SCOPE` pada General PRD tidak boleh ditambahkan kembali.

## Status Keputusan

| Status | Makna |
|---|---|
| `BASELINE` | Sudah ditetapkan pada General PRD atau artefak teknis yang dirujuk. |
| `PROPOSAL DISETUJUI` | Rekomendasi teknis telah disetujui dan menjadi pedoman. |
| `PENDING` | Belum ada keputusan final atau kontrak teknis lengkap. |
| `OUT OF SCOPE` | Tidak termasuk tanggung jawab Auth Service atau prototype CAZKA. |

---

## 1. Kontrol Dokumen

| Atribut | Nilai |
|---|---|
| Nama dokumen | Auth Service PRD |
| Document ID | `CAZKA-PRD-AUTH-001` |
| Versi | `0.8` |
| Status dokumen | v0.8; diselaraskan dengan database tunggal `cazka` dan secret melalui Spring Cloud Config |
| Parent PRD | `CAZKA-PRD-GEN-ENG-001` v1.1 (Final draft; product baseline tetap mengacu pada keputusan produk yang telah disetujui) |
| Service | Auth Service |
| Pemilik | Tim proyek CAZKA |
| Format | Markdown |

### 1.1 Riwayat Versi

| Versi | Tanggal | Perubahan | Status |
|---|---|---|---|
| 0.1 | 22 Nov 2026 | Draft awal Auth Service PRD berdasarkan General PRD, API Schema, Enum Catalog, dan ERD. | Superseded |
| 0.2 | 22 Nov 2026 | Penambahan engineering implementation convention: coding style, design patterns, package/folder structure, class responsibilities, transaction boundaries, dependency rules, dan test organization; selaras dengan General PRD v0.2. (Repository/konvensi engineering sebelumnya). | Draft untuk review |
| 0.3 | 22 Nov 2026 | Mengganti Flyway dengan manual SQL migration; menambahkan port Auth Service 8083, datasource/HikariCP, virtual threads, schema validation, dan prosedur migration manual. | Superseded |
| 0.4 | 22 Nov 2026 | Menetapkan satu runtime environment `development` untuk prototype; menyelaraskan logging, configuration, dan isolated testing tanpa environment runtime tambahan. | Superseded |
| 0.5 | 22 Nov 2026 | Mengacu pada satu General & Engineering PRD; menyesuaikan Spring Cloud Config Client dan menetapkan seluruh DTO Auth sebagai Java class, bukan record. | Superseded |
| 0.6 | 22 Nov 2026 | Mengacu pada ERD v0.2, menetapkan Logback sebagai implementasi untuk structured JSON, dan menyelaraskan logging dan cakupan dokumentasi engineering. | Superseded |
| 0.7 | 22 Nov 2026 | Memperbarui referensi ERD v0.3, memastikan Logback + SLF4J sebagai logging implementation, serta memperjelas penerapan logging terstruktur pada Auth Service. | Superseded |
| 0.8 | 22 Nov 2026 | Menetapkan Auth Service menggunakan satu database PostgreSQL `cazka` bersama seluruh service dengan table ownership logis; datasource credentials dan JWT signing secret diterima dari Spring Cloud Config yang mengambil secret dari AWS Secrets Manager. | Draft untuk review |

### 1.2 Artefak Sumber

| Sumber | Bagian yang digunakan |
|---|---|
| `CAZKA_General_Engineering_PRD_v1.1.md` | Product scope, repository topology, Auth ownership, API/security conventions, dan engineering standards lintas repository. |
| API Schema - `Teks yang ditempel (1).txt` | API-AUTH-01 sampai API-AUTH-04 dan contoh response. |
| `CAZKA_ERD_v0.4.dbml` | ERD `users` dan `auth_audit_logs`. |
| `Markdown yang ditempel (1)(1).md` | Enum `UserRole`: `OWNER`, `OPERATOR`. |

Jika ada konflik antara artefak lama dan General & Engineering PRD, gunakan keputusan terbaru pada dokumen induk dan masukkan konflik ke reconciliation list.

---

## 2. Ringkasan Service

Auth Service bertanggung jawab atas autentikasi akun pengelola dashboard CAZKA, penerbitan JWT access token dan refresh token, pembaruan access token, logout, penyediaan identitas pengguna yang sedang login, serta pencatatan audit autentikasi.

Auth Service digunakan oleh dashboard web untuk akun `OWNER` dan `OPERATOR`. Pelanggan yang menggunakan kartu RFID dan ESP32 tidak melakukan login melalui Auth Service.

### 2.1 Tanggung Jawab Utama

1. Memvalidasi username dan password.
2. Menolak akun yang tidak aktif.
3. Menerbitkan JWT access token dan refresh token setelah login berhasil.
4. Memvalidasi refresh token dan menerbitkan access token baru.
5. Memproses logout sesuai mekanisme token yang berlaku.
6. Menyediakan profil pengguna yang sedang terautentikasi.
7. Menyediakan identitas role untuk kebutuhan otorisasi endpoint.
8. Mencatat aktivitas autentikasi yang relevan dalam `auth_audit_logs`.

### 2.2 Batas Tanggung Jawab

- Auth Service mengelola identitas dan autentikasi pengguna dashboard.
- API Gateway dan backend menegakkan otorisasi berdasarkan role dan aturan akses endpoint. Auth Service bukan pengganti pemeriksaan otorisasi pada endpoint bisnis.
- Registry, Core, Billing, Card, Session, Telemetry, dan Analytics tetap memiliki tanggung jawab domain masing-masing.
- Auth Service tidak mengautentikasi kartu RFID pelanggan dan tidak mengelola saldo kartu.

---

## 3. Tujuan dan Kriteria Keberhasilan

### 3.1 Tujuan

- Hanya akun pengelola yang valid dan aktif dapat masuk ke dashboard.
- Setiap sesi dashboard memiliki access token dan refresh token sesuai API Schema.
- Access token yang kedaluwarsa tidak dapat digunakan untuk mengakses endpoint terlindungi.
- Refresh token yang tidak valid atau kedaluwarsa ditolak.
- Pengguna dapat melakukan logout.
- Informasi identitas dan role pengguna tersedia untuk frontend dan lapisan otorisasi backend.
- Aktivitas login/logout dapat ditelusuri melalui audit.

### 3.2 Kriteria Keberhasilan Minimum

| Area | Kriteria |
|---|---|
| Login | Kredensial valid dan akun aktif menghasilkan token serta profil role. |
| Invalid credentials | Username/password salah ditolak dengan `ERR_INVALID_CREDENTIALS`. |
| Inactive account | Akun nonaktif ditolak dengan `ERR_ACCOUNT_INACTIVE`. |
| Refresh | Refresh token valid menghasilkan access token baru. |
| Logout | Logout diproses dan dicatat pada audit. |
| Current user | Access token valid menghasilkan profil pengguna yang sesuai. |
| Authorization support | Role yang diberikan sesuai data akun dan digunakan untuk memeriksa akses endpoint. |
| Security | Password/token/secret tidak muncul pada log. |
| Traceability | Request dapat ditelusuri dengan `X-Request-Id`. |

---

## 4. Aktor dan Hak Akses

### 4.1 Aktor

| Aktor | Interaksi dengan Auth Service |
|---|---|
| OWNER | Login, refresh token, logout, mengambil profil. |
| OPERATOR | Login, refresh token, logout, mengambil profil. |
| Dashboard Frontend | Mengirim request autentikasi dan menggunakan token untuk API terlindungi. |
| API Gateway | Menggunakan identitas/token untuk pengamanan akses API dan meneruskan Request ID. |
| Backend Service | Menegakkan izin endpoint sesuai role dan kebijakan domain. |

### 4.2 Enum Role

Auth Service menggunakan enum `UserRole` yang sudah ada:

| Role | Definisi baseline |
|---|---|
| `OWNER` | Pemilik bisnis dengan akses dashboard penuh sesuai matriks hak akses dan endpoint. |
| `OPERATOR` | Petugas operasional dengan akses sesuai matriks hak akses dan endpoint. |

**Catatan reconciliation:** deskripsi lama pada Enum Catalog masih menyebut kemampuan Operator melakukan top-up kartu. Top-up melalui CAZKA telah dihapus dari scope. Deskripsi Enum Catalog harus diperbarui agar tidak menyatakan top-up sebagai izin aktif.

### 4.3 Otorisasi

1. Token membawa atau memungkinkan resolusi identitas pengguna dan role.
2. Endpoint terlindungi memerlukan autentikasi sesuai kontrak API.
3. API Gateway dan backend harus menegakkan hak akses yang didefinisikan pada API Schema dan General PRD.
4. Frontend boleh menyembunyikan menu yang tidak diizinkan, tetapi penyembunyian UI bukan kontrol keamanan.
5. Auth Service tidak boleh mengubah role berdasarkan input dari frontend saat login atau refresh.

Matriks akses terperinci mengikuti API Schema dan General PRD. Auth Service tidak boleh mengasumsikan semua endpoint dapat diakses oleh kedua role.

---

## 5. Ruang Lingkup

### 5.1 In Scope

- Login menggunakan username/password.
- Pengecekan status akun `is_active`.
- Penerbitan JWT access token dan refresh token.
- Refresh access token.
- Logout.
- Pengambilan profil pengguna saat ini.
- Penggunaan `OWNER` dan `OPERATOR` sebagai role.
- Audit aktivitas autentikasi.
- Penggunaan Request ID dan konfigurasi timeout sesuai General & Engineering PRD.

### 5.2 Out of Scope

- Login pelanggan melalui nomor telepon, email, atau social login.
- Autentikasi pengguna pelanggan atau kartu RFID.
- Registrasi mandiri pelanggan.
- Pengelolaan saldo dan transaksi kartu RFID.
- Top-up saldo melalui CAZKA.
- Payment gateway, e-wallet, atau integrasi pembayaran eksternal.
- Pengelolaan station, locker, device, tarif, maupun transaksi charging.
- Endpoint manajemen user, reset password, atau ganti password yang belum didefinisikan dalam API Schema.

### 5.3 Batasan API Saat Ini

API Schema saat ini hanya mendefinisikan empat endpoint Auth (`API-AUTH-01` s.d. `API-AUTH-04`). Endpoint untuk membuat akun, mengubah akun, menonaktifkan akun, mengganti password, atau reset password belum didefinisikan. Jangan mengimplementasikan endpoint tersebut sebagai bagian PRD ini tanpa keputusan tambahan.

---

## 6. Konteks Arsitektur dan Dependensi

### 6.1 Posisi Auth Service

```mermaid
flowchart LR
    FE[Dashboard Frontend] -->|Login / Refresh / Me / Logout| GW[API Gateway]
    GW --> AUTH[Auth Service]
    AUTH --> DB[(PostgreSQL database `cazka` (Auth-owned tables))]
    GW -->|Protected API + role context| SVC[Business Services]
    AUTH -.->|JWT identity and role| GW
```

### 6.2 Dependensi

| Dependensi | Kebutuhan |
|---|---|
| Dashboard Frontend | Menggunakan API-AUTH-01 sampai API-AUTH-04 dan menyimpan/mengirim token sesuai kebijakan keamanan frontend. |
| API Gateway | Routing, penerusan `X-Request-Id`, dan pengamanan akses API. |
| PostgreSQL database `cazka` (Auth-owned tables) | Menyimpan `users` dan `auth_audit_logs`. |
| Configuration / Secret Management | Menyediakan signing secret/key dan konfigurasi masa berlaku token tanpa hardcode. |
| Shared Logging | Menyimpan log terstruktur dengan Request ID tanpa credential sensitif. |

### 6.3 Teknologi Baseline

| Komponen | Baseline proyek |
|---|---|
| Language | Java 25 |
| Framework | Spring Boot 4.1.1 |
| Build tool | Maven |
| Group ID | `com.cazka` |
| API entry point | Spring Cloud Gateway |
| Database engine/topology | PostgreSQL 18, satu database `cazka` untuk semua service; Auth memiliki table ownership `users` dan `auth_audit_logs` |
| ORM/persistence | Spring Data JPA + Hibernate (PROPOSAL DISETUJUI) |
| Migration | Manual SQL migration; Flyway/Liquibase/auto-migration tidak digunakan (DISETUJUI) |
| Authentication token | JWT access token dengan RS256 dan refresh token server-side managed |
| Password hashing | Argon2id (PROPOSAL DISETUJUI; exact memory/time/parallelism parameters PENDING) |
| Access token TTL | 15 menit / 900 detik default (PROPOSAL DISETUJUI) |
| Refresh token TTL | 7 hari / 604800 detik default (PROPOSAL DISETUJUI) |
| Logging | Structured JSON, SLF4J, request/trace correlation, sensitive-data masking (PROPOSAL DISETUJUI) |

---

## 7. Alur Bisnis dan Use Case

### 7.1 Login Berhasil

1. Pengguna membuka dashboard.
2. Frontend mengirim `username` dan `password` ke `API-AUTH-01`.
3. Auth Service memvalidasi input.
4. Auth Service mencari akun berdasarkan `username`.
5. Auth Service memeriksa `is_active`.
6. Auth Service memverifikasi password terhadap `password_hash`.
7. Jika valid, Auth Service menerbitkan access token RS256 dengan default TTL 900 detik dan refresh token dengan default TTL 604800 detik. Refresh token hanya disimpan server-side dalam bentuk hash/digest.
8. Auth Service mengembalikan identitas user (`id`, `username`, `role`) dan `expiresInSeconds`.
9. Aktivitas login dicatat pada audit sesuai kebijakan audit.
10. Frontend menggunakan access token untuk mengakses API terlindungi.

### 7.2 Login Ditolak

| Kondisi | Hasil |
|---|---|
| Username/password salah | HTTP 401 dengan `ERR_INVALID_CREDENTIALS`. |
| Akun tidak aktif | HTTP 403 dengan `ERR_ACCOUNT_INACTIVE`. |
| Input wajib kosong/tidak valid | HTTP 400 dengan `ERR_VALIDATION_FAILED` dan daftar field errors. |

Pesan untuk username/password salah pada API Schema dibuat sama agar response tidak mengungkap apakah username tertentu terdaftar.

### 7.3 Refresh Token

1. Frontend mengirim `refreshToken` ke `API-AUTH-02`.
2. Auth Service mencari hash token dan memvalidasi expiry, status revocation, serta token-family state.
3. Jika valid, Auth Service melakukan rotation atomik: token lama ditandai revoked/replaced dan token baru diterbitkan serta hash-nya disimpan.
4. Auth Service mengembalikan `accessToken` baru dan `expiresInSeconds` yang merefleksikan TTL access token aktif (default 900 detik).
5. Jika token yang sudah dirotasi dipakai kembali, Auth Service mendeteksi reuse dan mencabut token family terkait.
6. Jika refresh token expired/tidak valid/revoked, Auth Service mengembalikan HTTP 401 dengan `ERR_REFRESH_TOKEN_EXPIRED`.

**Schema note:** kebijakan hash persistence, rotation, reuse detection, dan revocation telah disetujui secara engineering. ERD sumber belum memiliki tabel persistence refresh token; extension ERD diperlukan sebelum implementasi.

### 7.4 Logout

1. Pengguna yang sudah login meminta logout melalui `API-AUTH-03`.
2. Request membawa `refreshToken` sesuai API Schema.
3. Auth Service mencabut refresh token terkait secara server-side.
4. Aktivitas logout dicatat pada `auth_audit_logs`.
5. Response sukses mengembalikan `loggedOutAt`.

**Catatan access token:** logout menjamin refresh token tidak dapat digunakan kembali. Karena access token JWT bersifat stateless dengan TTL 15 menit, access token yang sudah terbit dapat tetap valid sampai expired kecuali mekanisme immediate access-token revocation ditambahkan. Keputusan apakah immediate invalidation diwajibkan masih `PENDING`; jangan mengklaim token access langsung tidak berlaku tanpa mekanisme nyata.

### 7.5 Mengambil Profil Pengguna Saat Ini

1. Frontend memanggil `API-AUTH-04` dengan header `Authorization: Bearer <accessToken>`.
2. Auth Service memvalidasi access token.
3. Auth Service mengambil data pengguna yang relevan.
4. Auth Service mengembalikan `id`, `username`, `role`, dan `isActive`.
5. Token expired menghasilkan HTTP 401 `ERR_TOKEN_EXPIRED`.
6. User tidak ditemukan menghasilkan HTTP 404 `ERR_USER_NOT_FOUND`.

---

## 8. Functional Requirements

| ID | Nama | Requirement | Prioritas | Acceptance Criteria |
|---|---|---|---|---|
| AUTH-FR-001 | Login dashboard | Auth Service menerima username/password dan memvalidasi kredensial. | Must | Kredensial valid pada akun aktif menghasilkan access token, refresh token, expiry, dan data user. |
| AUTH-FR-002 | Validasi akun aktif | Auth Service hanya mengizinkan akun dengan `is_active = true` untuk login. | Must | Akun nonaktif ditolak dengan HTTP 403 dan `ERR_ACCOUNT_INACTIVE`. |
| AUTH-FR-003 | Invalid credentials | Auth Service menolak pasangan username/password yang salah. | Must | Response HTTP 401 memakai `ERR_INVALID_CREDENTIALS` dan tidak membedakan username tidak ada dengan password salah. |
| AUTH-FR-004 | Input validation | Auth Service memvalidasi field wajib login. | Must | Field kosong menghasilkan HTTP 400, `ERR_VALIDATION_FAILED`, dan `errors` yang menyebut field bermasalah. |
| AUTH-FR-005 | Token issuance | Login berhasil menerbitkan JWT access token dan refresh token. | Must | Response sesuai struktur `API-AUTH-01`; role sesuai `users.role`. |
| AUTH-FR-006 | Refresh access token | Auth Service memvalidasi refresh token dan menerbitkan access token baru. | Must | Token valid menghasilkan `TOKEN_REFRESHED`; token expired/tidak valid ditolak `ERR_REFRESH_TOKEN_EXPIRED`. |
| AUTH-FR-007 | Logout | Auth Service memproses logout dengan refresh token dan mencatat aktivitas logout. | Must | Response mengikuti `API-AUTH-03`; refresh token tidak boleh terus dapat digunakan setelah logout berhasil sesuai strategi revocation yang ditetapkan. |
| AUTH-FR-008 | Current user profile | Auth Service menyediakan profil user dari access token. | Must | Response mengikuti `API-AUTH-04` dan hanya menampilkan id, username, role, isActive sesuai schema. |
| AUTH-FR-009 | Role identity | Auth Service mengeluarkan identitas role `OWNER` atau `OPERATOR` yang berasal dari akun. | Must | Role tidak dapat diubah melalui body login/refresh dan digunakan lapisan otorisasi backend. |
| AUTH-FR-010 | Authentication audit | Auth Service mencatat aktivitas login/logout yang relevan. | Must | Audit memiliki user, action, waktu, dan IP jika tersedia sesuai ERD. |
| AUTH-FR-011 | Request ID propagation | Auth Service menerima dan meneruskan `X-Request-Id` sesuai General & Engineering PRD. | Must | Request ID yang sama dapat ditemukan pada log lintas service dan response header. |
| AUTH-FR-012 | Secret protection | Password dan token tidak ditulis pada log. Signing key/secret tidak di-hardcode. | Must | Log test tidak mengandung password, access token, refresh token, atau signing secret. |

### 8.1 Ketentuan Acceptance

- Semua response public mengikuti envelope yang sudah ditetapkan API Schema.
- Contoh response bukan kredensial atau token sungguhan; nilai token dalam contoh hanya placeholder.
- Tidak boleh menambahkan field response yang mengubah kontrak tanpa pembaruan API Schema yang disetujui.
- Endpoint Auth tidak membutuhkan pagination.
- `idempotencyKey` tidak ditambahkan ke endpoint Auth karena tidak tercantum pada kontrak endpoint saat ini.

---

## 9. API Contract

### 9.1 Konvensi Umum

- Public base path: `/api/v1`.
- Auth API didefinisikan sebagai public API yang diakses dashboard melalui API Gateway.
- JSON menggunakan `camelCase`.
- Response envelope dipertahankan sesuai API Schema.
- Timestamp menggunakan ISO 8601; backend berkomunikasi dalam UTC.
- `X-Request-Id` digunakan sebagai HTTP header untuk tracing dan tidak perlu ditambahkan ke JSON body.

### 9.2 API-AUTH-01 — Login

| Atribut | Nilai |
|---|---|
| API ID | `API-AUTH-01` |
| Method | `POST` |
| Path | `/api/v1/auth/login` |
| Service | Auth Service |
| Access | Public (FE); tidak memerlukan token sebelum login |
| Traceability | `FR-SEC-01`, `AUTH-FR-001` s.d. `AUTH-FR-005` |

**Request body**

```json
{
  "username": "owner_admin",
  "password": "<password>"
}
```

**Success response — schema shape**

```json
{
  "success": true,
  "code": "LOGIN_SUCCESS",
  "message": "Login berhasil",
  "data": {
    "accessToken": "<jwt-access-token>",
    "refreshToken": "<refresh-token>",
    "expiresInSeconds": 3600,
    "user": {
      "id": "<user-uuid>",
      "username": "owner_admin",
      "role": "OWNER"
    }
  },
  "timestamp": "2026-10-18T10:00:00Z"
}
```

**Error response yang tercantum dalam API Schema**

| HTTP | Code | Kondisi |
|---:|---|---|
| 401 | `ERR_INVALID_CREDENTIALS` | Username atau password salah. |
| 403 | `ERR_ACCOUNT_INACTIVE` | Akun dinonaktifkan. |
| 400 | `ERR_VALIDATION_FAILED` | Input wajib kosong/tidak valid. |

### 9.3 API-AUTH-02 — Refresh Token

| Atribut | Nilai |
|---|---|
| API ID | `API-AUTH-02` |
| Method | `POST` |
| Path | `/api/v1/auth/refresh` |
| Service | Auth Service |
| Access | Public (FE) dengan refresh token pada body sesuai schema |
| Traceability | `FR-SEC-01`, `AUTH-FR-006` |

**Request body**

```json
{
  "refreshToken": "<refresh-token>"
}
```

**Success response — schema shape**

```json
{
  "success": true,
  "code": "TOKEN_REFRESHED",
  "message": "Token berhasil diperbarui",
  "data": {
    "accessToken": "<new-jwt-access-token>",
    "expiresInSeconds": 3600
  },
  "timestamp": "2026-10-18T10:55:00Z"
}
```

**Error response**

| HTTP | Code | Kondisi |
|---:|---|---|
| 401 | `ERR_REFRESH_TOKEN_EXPIRED` | Refresh token expired atau tidak valid. |

### 9.4 API-AUTH-03 — Logout

| Atribut | Nilai |
|---|---|
| API ID | `API-AUTH-03` |
| Method | `POST` |
| Path | `/api/v1/auth/logout` |
| Service | Auth Service |
| Access | `OWNER`, `OPERATOR` |
| Traceability | `FR-SEC-01`, Audit, `AUTH-FR-007`, `AUTH-FR-010` |

**Request body**

```json
{
  "refreshToken": "<refresh-token>"
}
```

**Success response — schema shape**

```json
{
  "success": true,
  "code": "LOGOUT_SUCCESS",
  "message": "Berhasil keluar dari sistem",
  "data": {
    "loggedOutAt": "2026-10-18T11:00:00Z"
  },
  "timestamp": "2026-10-18T11:00:00Z"
}
```

**Error response**

| HTTP | Code | Kondisi |
|---:|---|---|
| 401 | `ERR_UNAUTHORIZED` | Token autentikasi tidak valid atau tidak ditemukan. |

**Catatan kontrak:** API Schema mencantumkan role `OWNER, OPERATOR` dan body `refreshToken`. Penggunaan header `Authorization: Bearer <accessToken>` untuk endpoint logout harus ditegaskan secara eksplisit pada pembaruan API Schema agar konsisten dengan proteksi role; jangan mengubah body yang sudah ada.

### 9.5 API-AUTH-04 — Current User Profile

| Atribut | Nilai |
|---|---|
| API ID | `API-AUTH-04` |
| Method | `GET` |
| Path | `/api/v1/auth/me` |
| Service | Auth Service |
| Access | `OWNER`, `OPERATOR` |
| Traceability | `FR-SEC-01`, `AUTH-FR-008`, `AUTH-FR-009` |

**Request header**

```http
Authorization: Bearer <accessToken>
X-Request-Id: <request-id>
```

**Success response — schema shape**

```json
{
  "success": true,
  "code": "SUCCESS",
  "message": "Profil pengguna ditemukan",
  "data": {
    "id": "<user-uuid>",
    "username": "owner_admin",
    "role": "OWNER",
    "isActive": true
  },
  "timestamp": "2026-10-18T10:01:00Z"
}
```

**Error response yang tercantum dalam API Schema**

| HTTP | Code | Kondisi |
|---:|---|---|
| 401 | `ERR_TOKEN_EXPIRED` | Access token kedaluwarsa. |
| 404 | `ERR_USER_NOT_FOUND` | User yang direferensikan token tidak ditemukan. |

### 9.6 Response Envelope

**Success**

```json
{
  "success": true,
  "code": "<SUCCESS_CODE>",
  "message": "<message>",
  "data": {},
  "timestamp": "<ISO-8601-UTC>"
}
```

**Error**

```json
{
  "success": false,
  "code": "<ERROR_CODE>",
  "message": "<message>",
  "errors": null,
  "timestamp": "<ISO-8601-UTC>"
}
```

Format di atas adalah pola dokumentasi; struktur endpoint yang spesifik tetap mengikuti contoh API masing-masing.

---

## 10. Data Model dan Ownership

### 10.1 Tabel `users`

Auth Service memiliki tabel `users` sesuai ERD.

| Field | Type | Constraint / Keterangan |
|---|---|---|
| `id` | `uuid` | Primary key. |
| `username` | `varchar(50)` | Unique, not null. |
| `password_hash` | `varchar(255)` | Not null; hash password, bukan plaintext. |
| `role` | `varchar(20)` | Not null; nilai `OWNER` atau `OPERATOR`. |
| `is_active` | `boolean` | Default `true`. |
| `created_at` | `timestamptz` | Default `now()`. |
| `updated_at` | `timestamptz` | Waktu pembaruan terakhir. |

### 10.2 Tabel `auth_audit_logs`

| Field | Type | Constraint / Keterangan |
|---|---|---|
| `id` | `uuid` | Primary key. |
| `user_id` | `uuid` | Not null; referensi ke `users.id`. |
| `action` | `varchar(50)` | Not null; ERD saat ini menyebut `LOGIN`, `LOGOUT`, `MANUAL_OVERRIDE_OPEN_LOCKER`. |
| `target_id` | `uuid` | Nullable; ID loker jika action terkait manual override. |
| `ip_address` | `varchar(45)` | Nullable; mendukung IPv4/IPv6. |
| `created_at` | `timestamptz` | Default `now()`. |

### 10.3 Relasi

- `auth_audit_logs.user_id` mereferensikan `users.id`.
- Auth Service menjadi logical owner atas tabel `users` dan `auth_audit_logs` dalam database tunggal `cazka`. Rekomendasi database role khusus Auth dengan akses hanya ke tabel tersebut masih menunggu finalisasi role/GRANT model.
- Service lain tidak boleh mengubah tabel Auth secara langsung; interaksi dilakukan melalui kontrak service yang disepakati.

### 10.4 Data yang Tidak Boleh Disimpan sebagai Plaintext

- Password pengguna.
- Signing secret/private key JWT.
- Refresh token wajib disimpan dalam bentuk hash/digest server-side; token mentah hanya diberikan ke client pada saat issuance/rotation dan tidak dipersistenkan/logged.
- Credential sensitif lainnya.

### 10.5 Manual Schema Change Procedure

Auth Service tidak menggunakan Flyway/Liquibase dan tidak melakukan schema update otomatis. Jika ada perubahan ERD yang disetujui (contohnya tabel/kolom persistence refresh token), developer menyiapkan SQL bernomor pada `src/main/resources/db/manual/`, menyertakan pre-check, validation query, rollback/recovery notes, dan memperbarui `MANUAL_MIGRATION_LOG.md`. Script dijalankan manual oleh personel berwenang setelah review. Aplikasi menggunakan `ddl-auto: validate` untuk memeriksa mapping setelah schema tersedia.

### 10.6 Reconciliation dan PENDING pada ERD

1. ERD belum memiliki tabel eksplisit untuk persistence hash refresh token, token family, expiry, rotation, dan revocation. Kebijakan security sudah disetujui; struktur fisiknya wajib ditambahkan melalui ERD revision sebelum implementasi.
2. ERD `auth_audit_logs.action` memuat `MANUAL_OVERRIDE_OPEN_LOCKER`, sementara aksi manual unlock berasal dari Core Service. Pemilik pencatatan dan jalur event audit lintas service harus diputuskan agar tidak terjadi dual-write atau coupling database.
3. ERD belum memiliki field hasil login (sukses/gagal), reason, atau Request ID. Jika failed-login audit disyaratkan, perubahan ERD perlu ditentukan; application log JSON tidak menggantikan audit table.
4. Tidak ada tabel/field `last_login_at`; penambahannya tidak menjadi requirement tanpa persetujuan.
5. Nama table, kolom, constraints, dan index refresh token akan didefinisikan pada ERD extension, bukan diasumsikan sudah ada pada ERD sumber.

---

## 11. Business Rules

| ID | Rule | Ketentuan |
|---|---|---|
| AUTH-BR-001 | Akun aktif | Hanya akun `is_active = true` dapat login. |
| AUTH-BR-002 | Kredensial | Password dibandingkan terhadap `password_hash`; plaintext tidak disimpan. |
| AUTH-BR-003 | Role valid | Role akun hanya `OWNER` atau `OPERATOR`. |
| AUTH-BR-004 | Role source | Role berasal dari record user, bukan input login atau refresh. |
| AUTH-BR-005 | Access token | Endpoint terlindungi memerlukan access token yang valid dan belum expired. |
| AUTH-BR-006 | Refresh token | Refresh hanya berhasil jika refresh token valid dan memenuhi aturan masa berlaku/revocation yang ditetapkan. |
| AUTH-BR-007 | Logout | Logout harus mengakhiri kelayakan refresh token sesuai mekanisme token yang diimplementasikan. |
| AUTH-BR-008 | Generic credential error | Username/password salah menghasilkan error yang sama, `ERR_INVALID_CREDENTIALS`. |
| AUTH-BR-009 | Inactive account | Akun nonaktif menghasilkan `ERR_ACCOUNT_INACTIVE`. |
| AUTH-BR-010 | Audit | Aktivitas login/logout dicatat sesuai struktur audit yang tersedia dan keputusan audit final. |
| AUTH-BR-011 | Least privilege | Endpoint hanya dapat diakses role yang dicantumkan pada API Schema/access matrix. |
| AUTH-BR-012 | No customer auth | Auth Service hanya mengautentikasi akun dashboard, bukan pelanggan RFID. |

---

## 12. Security Requirements

| ID | Requirement | Acceptance / Verification |
|---|---|---|
| AUTH-SEC-001 | Password disimpan sebagai hash kuat; plaintext tidak disimpan. | Inspect database dan test login. |
| AUTH-SEC-002 | Password tidak pernah dikirim kembali pada response. | API contract test. |
| AUTH-SEC-003 | Password, token, signing secret, dan credential tidak dicatat pada log. | Log inspection test. |
| AUTH-SEC-004 | JWT ditandatangani menggunakan signing key/secret dari configuration atau secret management. | Configuration/security review. |
| AUTH-SEC-005 | Access token memiliki masa berlaku terbatas. | Expiry test. |
| AUTH-SEC-006 | Refresh token divalidasi dan tidak dapat dipakai setelah expired/revoked. | Refresh/revocation test sesuai mekanisme final. |
| AUTH-SEC-007 | Role authorization ditegakkan pada backend, bukan hanya frontend. | Negative authorization test. |
| AUTH-SEC-008 | Transport dashboard API menggunakan HTTPS pada runtime. | Runtime/security test. |
| AUTH-SEC-009 | Request ID dapat digunakan untuk trace, tetapi tidak mengandung credential. | Log review. |
| AUTH-SEC-010 | Secret tidak di-hardcode dalam source repository. | Repository/configuration review. |

### 12.1 Password Hashing

**PROPOSAL DISETUJUI:** gunakan Argon2id untuk password hashing.

- Password plaintext tidak boleh disimpan.
- Hash disimpan pada `users.password_hash` sesuai ERD.
- Password tidak boleh di-encrypt secara reversible.
- Exact memory cost, time cost, parallelism, salt length, dan hash format parameter masih `PENDING`; pilih parameter yang aman dan sesuai benchmark pada runtime development sebelum penggunaan operasional.
- Sediakan mekanisme rehash-on-login ketika parameter hash diperbarui, bila diperlukan.

### 12.2 JWT dan Refresh Token Lifecycle

| Parameter | Standar |
|---|---|
| Access token signing | RS256 |
| Access token TTL | 900 detik / 15 menit default |
| Refresh token TTL | 604800 detik / 7 hari default |
| Refresh storage | Hash/digest server-side; token mentah tidak disimpan |
| Refresh rotation | Setiap refresh berhasil menghasilkan refresh token baru dan menonaktifkan token lama |
| Reuse detection | Penggunaan ulang token lama yang sudah dirotasi menyebabkan token family terkait dicabut |
| Logout | Revoke refresh token server-side |

Ketentuan:
- Private signing key hanya tersedia pada Auth Service melalui secret/config management; verification public key dapat didistribusikan ke komponen yang perlu memvalidasi JWT melalui mekanisme yang aman.
- `expiresInSeconds` pada API login/refresh merefleksikan masa berlaku access token yang benar-benar diterbitkan; default adalah 900 detik dan nilai runtime berasal dari configuration pada satu environment `development`.
- Refresh token rotation harus atomik terhadap perubahan status token lama dan persist hash token baru.
- Reuse detection harus mencegah token yang telah dirotasi dipakai lagi dan mencabut token family sesuai kebijakan yang disetujui.
- Logout mencabut refresh token. Access token yang sudah terbit masih dapat berlaku sampai TTL habis, kecuali immediate invalidation diputuskan dan diimplementasikan terpisah.
- Jangan mengubah request body `API-AUTH-02` atau `API-AUTH-03` untuk mendukung token storage.

Masih `PENDING`: issuer, audience, exact claims, key rotation schedule, key ID (`kid`) policy, refresh token physical table design, immediate access token invalidation, dan efek `is_active=false` terhadap access token yang telah terbit. Lokasi penyimpanan private signing key sudah ditetapkan di AWS Secrets Manager; Auth Service menerimanya melalui Spring Cloud Config.

**Reconciliation:** API Schema contoh saat ini mencantumkan `expiresInSeconds: 3600`. Nilai contoh harus diperbarui menjadi default `900` atau dijelaskan sebagai nilai konfigurasi lama sebelum implementasi agar tidak konflik. Struktur endpoint/field tetap dipertahankan.

### 12.3 Brute Force dan Rate Limiting

Rate limiting login wajib disediakan pada edge dan/atau Auth Service dengan konfigurasi yang dapat diubah tanpa hardcode. Threshold, time window, IP/user keying, lockout/cooldown behavior, dan response detail masih `PENDING`. Jangan membuat account lockout permanen atau menambahkan CAPTCHA tanpa keputusan. Invalid credentials tetap memakai response generik `ERR_INVALID_CREDENTIALS` sesuai API Schema.

---

## 13. Audit dan Logging

### 13.1 Audit Minimum

Aktivitas berikut perlu dapat ditelusuri:

| Aktivitas | Audit target |
|---|---|
| Login | `auth_audit_logs`, action `LOGIN`. |
| Logout | `auth_audit_logs`, action `LOGOUT`. |
| Manual override | ERD lama mencantumkan `MANUAL_OVERRIDE_OPEN_LOCKER`; owner proses audit lintas service masih perlu diselaraskan dengan Core Service. |

### 13.2 Structured JSON Application Logging

Auth Service menggunakan **Logback** sebagai logging implementation dan SLF4J sebagai logging API, mengikuti General & Engineering PRD v1.1 Section 21.10. Konfigurasi disimpan pada `src/main/resources/logback-spring.xml`; output application log menggunakan structured JSON. Gunakan `logstash-logback-encoder` atau encoder JSON Logback setara yang telah disetujui, dengan versi dependency dipin dan diverifikasi kompatibilitasnya. `requestId`/correlation context disalurkan melalui MDC. Jangan gunakan Log4j2 atau `java.util.logging` sebagai logging implementation.

Contoh log login berhasil:

```json
{
  "timestamp": "2026-11-22T10:15:30.120Z",
  "level": "INFO",
  "service": "auth-service",
  "environment": "development",
  "logger": "com.cazka.auth.authentication.application.LoginUserUseCase",
  "message": "Dashboard login completed",
  "requestId": "req-7a9d45",
  "traceId": "4bf92f3577b34da6a3ce929d0e0e4736",
  "operation": "USER_LOGIN",
  "durationMs": 84,
  "outcome": "SUCCESS",
  "userId": "2ccbbd98-93cb-4c6f-bb2a-d1b2d8233f10"
}
```

Field standar: `timestamp`, `level`, `service`, `environment`, `logger`, `message`, `requestId` (bila HTTP), `traceId`/`spanId` (bila tersedia), `operation`, `durationMs` (bila diukur), `outcome`, `errorCode` (bila ada), dan `userId` (bila aman/relevan). Jangan mengisi field yang tidak relevan secara paksa.

### 13.2.1 Operation dan Log-Level Map

| Operation | Kondisi | Level | Context yang boleh dicatat |
|---|---|---|---|
| `USER_LOGIN` | Berhasil | INFO | requestId, traceId, durationMs, outcome, userId |
| `USER_LOGIN` | Invalid credentials | WARN | requestId, traceId, durationMs, outcome, errorCode; jangan log username/password |
| `USER_LOGIN` | Account inactive | WARN | requestId, durationMs, outcome, errorCode; userId bila tersedia dan aman |
| `TOKEN_REFRESH` | Berhasil | INFO | requestId, traceId, durationMs, outcome, userId |
| `TOKEN_REFRESH` | Expired/invalid/revoked/reuse | WARN | requestId, traceId, durationMs, outcome, errorCode; token value dilarang |
| `USER_LOGOUT` | Berhasil | INFO | requestId, traceId, durationMs, outcome, userId |
| `USER_LOGOUT` | Gagal karena dependency/internal error | ERROR | requestId, traceId, durationMs, errorCode, safe exception context |
| `TOKEN_VALIDATE` | Token expired/invalid | WARN atau DEBUG sesuai volume/policy | requestId, outcome, errorCode; token mentah dilarang |

### 13.2.2 Sensitive Data Masking

Dilarang mencatat password, `password_hash`, access token, refresh token mentah, Authorization header utuh, JWT private key, secret, raw request body login, cookie/session secret, atau credential lainnya. Jangan melakukan automatic DTO/object dump karena objek autentikasi dapat berisi credential. Untuk debugging, gunakan allowlist field yang aman.

### 13.2.3 Exception Logging

Stack trace dicatat satu kali pada boundary yang menangani exception. Jangan log exception yang sama pada setiap layer saat di-rethrow. API response tidak boleh membocorkan stack trace, SQL, token, key, atau detail internal.

### 13.2.4 Audit vs Application Log

`auth_audit_logs` digunakan untuk jejak aktivitas autentikasi/administratif sesuai ERD. Application log digunakan untuk troubleshooting dan observability. Application log `INFO/WARN` tidak menggantikan audit record. Failed-login audit untuk username yang tidak terdaftar belum dapat dipastikan melalui `auth_audit_logs.user_id NOT NULL`; perubahan model audit tetap PENDING.

### 13.3 IP Address

`auth_audit_logs.ip_address` memiliki panjang 45 karakter. Jika request melalui API Gateway, sumber IP harus diambil dari mekanisme proxy/header tepercaya yang telah dikonfigurasi. Jangan mempercayai header forwarding yang dapat dipalsukan dari client publik tanpa validasi gateway.

---

## 14. Error Handling

| HTTP Status | Error Code | Trigger | Perilaku |
|---:|---|---|---|
| 400 | `ERR_VALIDATION_FAILED` | Username/password kosong atau input tidak valid. | Mengembalikan field errors sesuai response schema. |
| 401 | `ERR_INVALID_CREDENTIALS` | Username/password salah. | Pesan generik; tidak mengungkap field mana yang salah. |
| 401 | `ERR_REFRESH_TOKEN_EXPIRED` | Refresh token expired/tidak valid. | Frontend perlu meminta login ulang. |
| 401 | `ERR_UNAUTHORIZED` | Token autentikasi tidak valid/tidak ditemukan pada logout. | Akses ditolak. |
| 401 | `ERR_TOKEN_EXPIRED` | Access token expired saat mengambil profil. | Frontend dapat mencoba refresh sesuai flow. |
| 403 | `ERR_ACCOUNT_INACTIVE` | Akun tidak aktif. | Login ditolak. |
| 404 | `ERR_USER_NOT_FOUND` | User pada token tidak ditemukan. | Request tidak dapat dilanjutkan. |

Error response harus menggunakan format yang sudah ada pada API Schema. Jangan membuat format envelope baru untuk Auth Service.

---

## 15. Non-Functional Requirements

| ID | Kategori | Requirement | Status / Verifikasi |
|---|---|---|---|
| AUTH-NFR-001 | Security | Password disimpan dengan hash kuat. | Wajib; security review. |
| AUTH-NFR-002 | Security | Token dan secret tidak bocor ke log. | Wajib; log inspection. |
| AUTH-NFR-003 | Reliability | Refresh/logout tidak menghasilkan state token yang ambigu. | Wajib; integration test untuk atomic rotation/revocation. |
| AUTH-NFR-004 | Maintainability | Masa berlaku token, signing secret/key reference, dan HTTP timeout dikelola melalui configuration. | Wajib; configuration test. |
| AUTH-NFR-005 | Traceability | Request ID dipertahankan lintas Gateway dan Auth Service. | Wajib; log correlation test. |
| AUTH-NFR-006 | Compatibility | Response dan error tetap sesuai API Schema. | Wajib; API contract test. |
| AUTH-NFR-007 | Performance | Login, refresh, logout, dan current-user response harus layak untuk dashboard. | Target angka response time `PENDING`; ukur pada prototype. |
| AUTH-NFR-008 | Availability | Auth Service harus tersedia ketika dashboard perlu login atau memperbarui token. | Target availability `PENDING`; mengikuti runtime NFR. |

Target response time, availability, concurrency, dan recovery time belum ditentukan dalam General PRD; jangan menuliskan angka target tanpa persetujuan.

---

## 16. Configuration

Auth Service mengambil konfigurasi terpusat melalui Spring Cloud Config Client dari Config Server pada repository `infrastructure`. Nama aplikasi untuk lookup adalah `auth-service`; konfigurasi service-specific berada pada konfigurasi `auth-service` untuk satu environment `development`. Datasource username/password dan JWT signing key diambil Config Server dari AWS Secrets Manager dan dikembalikan sebagai resolved configuration properties kepada Auth Service. Auth Service tidak mengambil secret langsung dari AWS Secrets Manager, tidak memiliki IAM permission ke Secrets Manager, dan tidak memerlukan secret injection terpisah dari deployment/environment. Secret tidak boleh disimpan plaintext di Git, YAML, atau log.


Auth Service mengikuti keputusan satu runtime environment `development` untuk prototype CAZKA. Tidak ada profile runtime tambahan pada scope prototype ini. Developer-local execution dan Testcontainers adalah mekanisme kerja/pengujian, bukan runtime environment tambahan.


Konfigurasi berikut harus externalized dan tidak boleh di-hardcode. Config Server adalah satu-satunya komponen yang mengambil secret dari AWS Secrets Manager; Auth Service menerima resolved values melalui Spring Cloud Config Client.

### 16.1 Spring Boot Runtime dan Database

Auth Service menggunakan port default `8083` dan nama aplikasi `auth-service`. Konfigurasi datasource mengikuti General & Engineering PRD Section 21.7:

```yaml
server:
  port: ${CAZKA_SERVER_PORT:8083}

spring:
  application:
    name: auth-service
  threads:
    virtual:
      enabled: true
  datasource:
    url: jdbc:postgresql://${CAZKA_POSTGRES_HOST:localhost}:${CAZKA_POSTGRES_PORT:5432}/${CAZKA_POSTGRES_DATABASE:cazka}
    username: ${CAZKA_POSTGRES_USERNAME}
    password: ${CAZKA_POSTGRES_PASSWORD}
    hikari:
      maximum-pool-size: 15
      minimum-idle: 5
      connection-timeout: 2000
  jpa:
    open-in-view: false
    hibernate:
      ddl-auto: validate
```

Auth Service tidak menjalankan DDL atau migration saat startup. Perubahan tabel `users`, `auth_audit_logs`, atau usulan persistence refresh token harus disiapkan sebagai SQL manual yang direview dan dijalankan terpisah oleh personel berwenang. Jangan menambahkan Flyway dependency atau `spring.flyway` configuration.

| Parameter | Tujuan | Default/status |
|---|---|---|
| Server port | Port lokal Auth Service | `8083` default; configurable melalui `CAZKA_SERVER_PORT` |
| Application name | Identitas service pada Spring Boot | `auth-service` |
| Datasource URL | Koneksi ke satu database `cazka` | `CAZKA_POSTGRES_HOST`, `CAZKA_POSTGRES_PORT`, `CAZKA_POSTGRES_DATABASE`; resolved melalui Spring Cloud Config |
| Datasource username/password | Credential database Auth Service pada database `cazka` | `CAZKA_POSTGRES_USERNAME` dan `CAZKA_POSTGRES_PASSWORD` berasal dari AWS Secrets Manager melalui Config Server; bukan injected langsung ke service. Role khusus Auth direkomendasikan, privilege final PENDING |
| HikariCP | Connection pool | Maximum 15, minimum idle 5, connection timeout 2000 ms |
| Virtual threads | Spring Boot runtime | Enabled `true` |
| Hibernate DDL | Validasi mapping | `ddl-auto: validate`; tidak membuat/mengubah schema |
| JWT signing private key reference | Signing RS256 access JWT | Wajib; AWS Secrets Manager melalui Spring Cloud Config |
| JWT verification public key reference | Verifikasi JWT oleh Auth/consumer yang diberi izin | Wajib; distribution/key rotation PENDING |
| Access token TTL | Masa berlaku access token | 900 detik / 15 menit (PROPOSAL DISETUJUI); configurable |
| Refresh token TTL | Masa berlaku refresh token | 604800 detik / 7 hari (PROPOSAL DISETUJUI); configurable |
| Argon2id parameters | Memory/time/parallelism | Exact value PENDING; benchmark/security review |
| Refresh-token hashing strategy | Hash/digest storage | Wajib hash/digest; exact keyed/unkeyed implementation dan schema mapping didokumentasikan sebelum implementation |
| Refresh reuse policy | Revoke token family ketika token lama digunakan kembali | PROPOSAL DISETUJUI |
| Login rate-limit threshold/window | Batasi percobaan login | Wajib tersedia; angka dan behavior PENDING |
| HTTP connect timeout | Timeout koneksi downstream jika ada | Shared configuration; nilai runtime development |
| HTTP response/read timeout | Timeout response downstream jika ada | Shared configuration; nilai runtime development |
| Spring Cloud Config Server | Sumber seluruh konfigurasi/secret Auth | Config Server pada repository `infrastructure`; secret backend AWS Secrets Manager; client auth/per-application scope tetap PENDING |
| Issuer/audience/claims | JWT validation policy | PENDING |

Semua secret dilarang berada dalam Git, image, application log, test fixture committed, atau contoh konfigurasi selain placeholder.

Config Server mengambil secret di AWS Secrets Manager menggunakan IAM role milik Config Server, lalu menyuplai konfigurasi khusus `auth-service`. Auth Service tidak memiliki AWS Secrets Manager permission. Secret yang diterima tetap berada di memory/configuration property source Auth Service dan wajib dimasking dari log/Actuator/diagnostic output. Config Server harus membatasi client berdasarkan application identity agar Auth tidak dapat meminta secret milik service lain; metode client identity/authentication masih PENDING.

---

## 17. Testing Strategy dan Test Cases

Gunakan testing convention CAZKA yang telah disetujui:

- Unit test: JUnit 5 dan Mockito.
- Integration test: Spring Boot Test dan Testcontainers.
- API contract test: berdasarkan API Schema.
- End-to-end/system integration: melalui API Gateway dengan database test.
- Gunakan database dan credential runtime `development`; automated test memakai database disposable/Testcontainers, akun, token, signing secret, dan credential khusus test yang terisolasi. Ini bukan environment runtime kedua.
- Jangan menggunakan data transaksi prototype aktif atau credential operasional pada automated test.

### 17.1 Unit Test

| Test ID | Skenario | Expected result |
|---|---|---|
| AUTH-UT-001 | Username dan password valid, akun aktif. | Credential verification sukses. |
| AUTH-UT-002 | Password salah. | Login ditolak sebagai invalid credentials. |
| AUTH-UT-003 | Username tidak ditemukan. | Login ditolak dengan response generik invalid credentials. |
| AUTH-UT-004 | Akun nonaktif. | Login ditolak sebagai account inactive. |
| AUTH-UT-005 | Username kosong. | Validation error. |
| AUTH-UT-006 | Password kosong. | Validation error. |
| AUTH-UT-007 | Role user OWNER. | Token/profile memuat OWNER. |
| AUTH-UT-008 | Role user OPERATOR. | Token/profile memuat OPERATOR. |
| AUTH-UT-009 | Refresh token expired. | Refresh ditolak. |
| AUTH-UT-010 | User tidak ditemukan saat current-user lookup. | `ERR_USER_NOT_FOUND`. |

### 17.2 Integration Test

| Test ID | Skenario | Expected result |
|---|---|---|
| AUTH-IT-001 | Login melalui API Gateway. | Response dan header sesuai kontrak. |
| AUTH-IT-002 | Login akun nonaktif. | HTTP 403 dan code sesuai schema. |
| AUTH-IT-003 | Refresh token valid. | Access token baru diterbitkan. |
| AUTH-IT-004 | Refresh token expired/tidak valid. | HTTP 401 dan `ERR_REFRESH_TOKEN_EXPIRED`. |
| AUTH-IT-005 | Logout berhasil. | Audit logout tersimpan dan mekanisme revocation dijalankan. |
| AUTH-IT-006 | Current user menggunakan access token valid. | Profil sesuai database. |
| AUTH-IT-007 | Current user dengan access token expired. | HTTP 401 dan `ERR_TOKEN_EXPIRED`. |
| AUTH-IT-008 | Role tidak diizinkan mengakses endpoint bisnis. | Ditolak oleh lapisan otorisasi. |
| AUTH-IT-009 | Request tanpa X-Request-Id. | Gateway membuat Request ID dan meneruskannya. |
| AUTH-IT-010 | Request dengan X-Request-Id. | ID yang sama terlihat pada log Gateway dan Auth. |
| AUTH-IT-011 | Log inspeksi pada login gagal/berhasil. | Tidak ada password/token mentah di log. |

### 17.3 API Contract Test

- Nama route, method, request body, response envelope, code, message, dan timestamp sesuai API Schema.
- Login tidak mengembalikan password atau password hash.
- Refresh tidak mengubah bentuk body dari `{ "refreshToken": "..." }`.
- Logout tetap menerima body `refreshToken` sesuai schema.
- Current user tetap menggunakan `Authorization: Bearer <accessToken>`.
- Role hanya `OWNER` atau `OPERATOR`.

### 17.4 Security Test

- Password salah tidak membocorkan apakah username terdaftar.
- Akun nonaktif tidak memperoleh token.
- Token expired ditolak.
- Refresh token invalid/expired ditolak.
- Token yang telah logout tidak dapat direfresh lagi setelah mekanisme revocation final tersedia.
- Role tampering tidak mengubah role yang ditetapkan server.
- Password dan token tidak muncul pada logs.

---

## 18. Acceptance Criteria Service-Level

Auth Service dinyatakan memenuhi PRD ini apabila:

1. `API-AUTH-01` berjalan sesuai request, success response, dan error response yang didefinisikan.
2. Akun nonaktif ditolak.
3. Login dengan kredensial salah menghasilkan error generik yang ditetapkan.
4. `API-AUTH-02` dapat memperbarui access token melalui refresh token valid.
5. Refresh token yang expired/tidak valid ditolak.
6. `API-AUTH-03` melakukan logout dan menghasilkan audit record.
7. `API-AUTH-04` mengembalikan profil user yang sesuai dengan token dan database.
8. Role berasal dari database dan tidak dapat dimanipulasi oleh client.
9. Endpoint bisnis yang dilindungi menegakkan role di backend.
10. Request ID diteruskan sesuai General & Engineering PRD.
11. Password, token, dan secret tidak terekspos ke log.
12. Unit, integration, API contract, dan security tests yang relevan lulus.
13. PENDING yang memengaruhi token claims/key management, refresh-token ERD extension, access-token invalidation, bootstrap account, dan rate-limit threshold telah ditutup sebelum penerapan operasional.

---

## 19. Risks dan Mitigations

| Risk ID | Risiko | Dampak | Mitigasi |
|---|---|---|---|
| AUTH-R-001 | ERD belum menyediakan persistence refresh token. | Rotation/reuse detection/revocation tidak dapat dijalankan secara benar. | Tambahkan ERD extension dan siapkan SQL manual migration yang direview sebelum implementasi. |
| AUTH-R-002 | RS256 private key disimpan di source code atau log. | Token dapat dipalsukan atau disalahgunakan. | Secret management, key access restriction, dan log redaction. |
| AUTH-R-003 | Role hanya diperiksa di frontend. | User dapat memanggil endpoint terlarang secara manual. | Enforcement di Gateway/backend dan negative authorization tests. |
| AUTH-R-004 | Akun nonaktif masih dapat memakai access token yang telah diterbitkan. | Akses dapat bertahan sampai token expired jika tidak ada pemeriksaan/revocation tambahan. | Tentukan kebijakan invalidasi token ketika akun dinonaktifkan. |
| AUTH-R-005 | Credential stuffing/brute force. | Akses tidak sah ke dashboard. | Login rate limiting wajib; threshold dan temporary block policy PENDING. |
| AUTH-R-006 | Audit login tidak membedakan sukses/gagal. | Investigasi keamanan terbatas. | Evaluasi field outcome/reason dan perubahan ERD. |

---

## 20. Pending Decisions dan Open Issues

Hal berikut tetap belum ditetapkan oleh API Schema, ERD, atau keputusan proyek. Security baseline yang sudah disetujui tidak diulang sebagai pending.

| ID | Pertanyaan / Keputusan | Mengapa diperlukan | Status |
|---|---|---|---|
| AUTH-P-001 | Bagaimana akun OWNER pertama dibuat (bootstrap/seed/admin setup)? | Tidak ada endpoint create user pada API Schema saat ini. | PENDING |
| AUTH-P-002 | Bagaimana akun OPERATOR dibuat, diubah, dan dinonaktifkan? | User management endpoint/proses administrasi belum ditetapkan. | PENDING |
| AUTH-P-003 | Apakah perlu password change/reset endpoint? | Tidak ada pada API Schema saat ini; jangan menambahkan endpoint tanpa keputusan. | PENDING |
| AUTH-P-004 | Exact Argon2id parameters (memory/time/parallelism), salt/hash encoding, dan rehash policy. | Algoritma Argon2id telah dipilih; parameter operasional perlu benchmark/security review. | PENDING |
| AUTH-P-005 | JWT issuer, audience, exact claims, `kid`, key storage provider, dan key rotation policy. | RS256 telah dipilih; validation/rotation profile belum ditentukan. | PENDING |
| AUTH-P-006 | Physical schema refresh token (table/column/index/constraints) dan hash implementation detail. | Policy storage-hash/rotation/reuse disetujui, tetapi ERD sumber belum menyediakan tabelnya. | PENDING ERD extension |
| AUTH-P-007 | Apakah access token harus langsung tidak valid setelah logout? | Baseline mencabut refresh token; access token stateless bisa valid sampai TTL 15 menit. | PENDING |
| AUTH-P-008 | Dampak penonaktifan user terhadap access token yang masih berlaku. | Menentukan immediate denial atau expiry behavior. | PENDING |
| AUTH-P-009 | Failed-login audit: apakah wajib masuk audit table dan perubahan ERD apa yang dibutuhkan? | ERD tidak memiliki outcome/reason dan `user_id` not null tidak mencakup unknown username. | PENDING |
| AUTH-P-010 | Pemilik dan jalur pencatatan `MANUAL_OVERRIDE_OPEN_LOCKER` pada `auth_audit_logs`. | Manual unlock berasal dari Core Service; hindari coupling database atau audit ganda. | PENDING |
| AUTH-P-011 | Apakah API-AUTH-03 memerlukan `Authorization: Bearer <accessToken>` selain `refreshToken` body? | API Schema mencantumkan role OWNER/OPERATOR tetapi contoh request belum menunjukkan header. | PENDING API clarification |
| AUTH-P-012 | Login rate-limit threshold, window, keying strategy, dan temporary block policy. | Rate limiting wajib tersedia tetapi angka dan behavior belum ditetapkan. | PENDING |
| AUTH-P-013 | Target performance, availability, concurrency, dan recovery Auth Service. | General PRD belum menetapkan target numerik. | PENDING |
| AUTH-P-014 | Refresh token raw format (opaque random token atau signed token) dan client-side storage policy. | API Schema hanya menyebut field `refreshToken`, bukan format/internal transport storage. | PENDING |

---

---

## 21. Reconciliation Checklist

| Artefak | Tindakan |
|---|---|
| API Schema | Pertahankan API-AUTH-01 sampai API-AUTH-04. Tegaskan Authorization header untuk logout bila disetujui. Jangan menambahkan user management endpoint tanpa keputusan. |
| ERD | Pertahankan tabel `users` dan `auth_audit_logs`. Finalisasi kebutuhan persistence/revocation refresh token dan detail audit failed login. |
| Enum Catalog | Pertahankan `UserRole.OWNER` dan `UserRole.OPERATOR`. Hapus deskripsi izin Operator melakukan top-up karena top-up DROPPED. |
| Engineering Convention | Terapkan Section 21 pada `CAZKA_General_Engineering_PRD_v1.1.md`: package-by-feature/lightweight hexagonal, Java formatting, PostgreSQL/JPA dengan manual SQL migration, structured JSON logging, Argon2id/RS256/token lifecycle, Git/build/testing/observability. |
| General PRD | Tidak ada perubahan scope produk yang diusulkan oleh dokumen ini. |

---

## 22. Definition of Done

Auth Service PRD/implementation dapat dinyatakan selesai untuk scope yang disetujui apabila:

- [ ] Keempat API Auth sesuai API Schema.
- [ ] Login valid/invalid/inactive telah diuji.
- [ ] Refresh flow telah diuji.
- [ ] Logout dan audit flow telah diuji.
- [ ] Current-user profile telah diuji.
- [ ] Role identity dan authorization integration telah diuji.
- [ ] Response envelope tidak menyimpang dari API Schema.
- [ ] Request ID diteruskan dan tercatat.
- [ ] Secret dan credential tidak bocor ke log/repository.
- [ ] Unit, integration, contract, dan security tests lulus.
- [ ] Seluruh keputusan PENDING yang memengaruhi token lifecycle dan account bootstrap telah ditutup sebelum penerapan operasional.
- [ ] Dokumen API/ERD/Enum yang terdampak diperbarui dan saling konsisten.

---

## Lampiran A. Daftar Endpoint Auth

| API ID | Method | Path | Akses |
|---|---|---|---|
| `API-AUTH-01` | POST | `/api/v1/auth/login` | Public (FE) |
| `API-AUTH-02` | POST | `/api/v1/auth/refresh` | Public (FE), refresh token pada body |
| `API-AUTH-03` | POST | `/api/v1/auth/logout` | OWNER, OPERATOR |
| `API-AUTH-04` | GET | `/api/v1/auth/me` | OWNER, OPERATOR |

## Lampiran B. Glossary

| Istilah | Definisi |
|---|---|
| Authentication | Proses memverifikasi identitas akun pengguna. |
| Authorization | Proses menentukan apakah pengguna boleh mengakses operasi tertentu. |
| Access token | Token berumur terbatas untuk mengakses endpoint terlindungi. |
| Refresh token | Token untuk meminta access token baru. |
| JWT | JSON Web Token yang digunakan sebagai token autentikasi sesuai API Schema. |
| OWNER | Role pemilik bisnis CAZKA. |
| OPERATOR | Role petugas operasional CAZKA. |
| Request ID | Identifier tracing lintas request/service melalui `X-Request-Id`. |
| Password hash | Representasi hasil password hashing; bukan password asli. |
| Token revocation | Mekanisme membuat token tidak lagi dapat digunakan sebelum expiry alaminya. |

## Lampiran C. Review Notes

- Dokumen ini adalah PRD individual pertama dan masih berstatus draft untuk review.
- Kontrak endpoint diambil dari API Schema yang tersedia; tidak ada endpoint Auth baru yang ditambahkan.
- Struktur database mempertahankan tabel `users` dan `auth_audit_logs` dari ERD sumber.
- Detail token lifecycle, bootstrap akun, account management, audit outcome, dan beberapa aspek security tetap diberi status PENDING karena belum didukung keputusan atau schema yang tersedia.
- Persetujuan dokumen ini tidak otomatis menyetujui perubahan API/ERD yang masih berstatus PENDING.


---

## 23. Engineering Implementation Convention — Auth Service

Auth Service mengikuti Section 21 pada `CAZKA_General_Engineering_PRD_v1.1.md`. Bagian ini menetapkan implementasi spesifik Auth Service: module boundaries, package tree, class responsibility, data flow, token security, transaction, logging, dan testing.

### 23.1 Architecture dan Dependency Direction

Auth Service memakai Lightweight Hexagonal Architecture dengan package-by-feature.

- Inbound adapter: `AuthController` untuk API-AUTH-01 sampai API-AUTH-04.
- Application: use case login, refresh, logout, dan current-user.
- Domain: akun pengguna, role, refresh-token lifecycle, serta audit policy yang memang dimiliki Auth.
- Outbound adapters: JPA persistence, password hashing, JWT signing/verification, dan audit persistence.
- Domain tidak bergantung pada Spring MVC, JPA, servlet request, atau library JWT.
- Controller tidak mengandung password hashing, JWT signing, SQL query, atau audit persistence.
- API Gateway tidak menjadi pemilik akun atau token state.

### 23.2 Design Patterns yang Digunakan

| Pattern | Penerapan Auth | Alasan/batas |
|---|---|---|
| Lightweight Hexagonal | Controller inbound adapter; repository/token/password adapters outbound. | Memisahkan use case dari transport/persistence/library. |
| Dependency Injection | Constructor injection melalui Spring. | Testability dan dependency eksplisit. |
| Repository | User, audit, dan refresh-token persistence port/adapter. | Data access tidak mencampur use case. |
| Adapter | Argon2id password encoder, RS256 JWT implementation, JPA persistence. | Mengisolasi framework/library. |
| DTO + Mapper | Request/response API dipisah dari User domain/JPA entity. | API contract tidak terikat schema persistence. |
| Transaction boundary | Refresh rotation atomik; audit write sesuai policy. | Mencegah dua refresh token valid karena race/partial write. |
| Idempotency/concurrency control | Refresh token hanya dapat dikonsumsi sekali; duplicate/reuse ditolak dan token family direvoke sesuai rule. | Mengamankan token rotation/reuse. |

Strategy/Factory/Builder tidak diwajibkan pada implementasi Auth awal karena belum ada variasi algoritma/pembuatan objek yang memerlukannya. Tambahkan hanya bila kebutuhan muncul.

### 23.3 Feature Package Structure

```text
auth-service/
├── README.md
├── pom.xml
├── mvnw
├── mvnw.cmd
├── containerfile
├── .gitignore
└── src/
    ├── main/
    │   ├── java/com/cazka/auth/
    │   │   ├── AuthServiceApplication.java
    │   │   ├── shared/
    │   │   │   ├── config/
    │   │   │   │   ├── AuthProperties.java
    │   │   │   │   └── SecurityConfiguration.java
    │   │   │   ├── error/
    │   │   │   │   └── GlobalExceptionHandler.java
    │   │   │   └── observability/
    │   │   │       └── RequestCorrelationConfiguration.java
    │   │   ├── authentication/
    │   │   │   ├── api/
    │   │   │   │   ├── AuthController.java
    │   │   │   │   ├── request/
    │   │   │   │   │   ├── LoginRequest.java
    │   │   │   │   │   └── RefreshTokenRequest.java
    │   │   │   │   └── response/
    │   │   │   │       ├── LoginResponse.java
    │   │   │   │       ├── RefreshTokenResponse.java
    │   │   │   │       ├── LogoutResponse.java
    │   │   │   │       └── CurrentUserResponse.java
    │   │   │   ├── application/
    │   │   │   │   ├── LoginUserUseCase.java
    │   │   │   │   ├── RefreshAccessTokenUseCase.java
    │   │   │   │   ├── LogoutUserUseCase.java
    │   │   │   │   └── GetCurrentUserUseCase.java
    │   │   │   ├── domain/
    │   │   │   │   ├── AuthenticatedUser.java
    │   │   │   │   ├── RefreshTokenFamily.java
    │   │   │   │   └── exception/
    │   │   │   └── infrastructure/
    │   │   │       ├── password/
    │   │   │       │   └── Argon2PasswordHasher.java
    │   │   │       ├── jwt/
    │   │   │       │   └── RsaJwtTokenProvider.java
    │   │   │       └── persistence/
    │   │   │           └── refresh_token/
    │   │   └── user/
    │   │       ├── api/                 # hanya bila ada kebutuhan profile endpoint adapter
    │   │       ├── application/
    │   │       ├── domain/
    │   │       │   ├── UserAccount.java
    │   │       │   └── UserRole.java
    │   │       └── infrastructure/
    │   │           └── persistence/
    │   │               ├── UserJpaEntity.java
    │   │               ├── SpringDataUserRepository.java
    │   │               └── UserRepositoryAdapter.java
    │   │   └── audit/
    │   │       ├── application/
    │   │       │   └── AuthenticationAuditService.java
    │   │       ├── domain/
    │   │       │   └── AuthenticationAuditEvent.java
    │   │       └── infrastructure/
    │   │           └── persistence/
    │   │               ├── AuthAuditLogJpaEntity.java
    │   │               ├── SpringDataAuthAuditLogRepository.java
    │   │               └── AuthAuditLogRepositoryAdapter.java
    │   └── resources/
    │       ├── application.yml
    │       └── db/manual/
    │           ├── README.md
    │           ├── 001__initial_auth_schema.sql
    │           └── MANUAL_MIGRATION_LOG.md
    └── test/
        ├── java/com/cazka/auth/
        │   ├── authentication/
        │   │   ├── api/
        │   │   ├── application/
        │   │   ├── domain/
        │   │   └── infrastructure/
        │   ├── user/
        │   ├── audit/
        │   └── support/
        └── resources/
            └── fixtures/
```

**Catatan implementasi:**
- `db/manual/` menyimpan SQL migration Auth Service. Script dijalankan manual setelah review dan persetujuan, tidak otomatis saat aplikasi startup.
- `refresh_token` package pada tree menunjukkan kebutuhan adapter/persistence; bukan bukti bahwa tabel refresh token sudah ada di ERD saat ini.
- Package `user/api` boleh tidak ada bila current-user endpoint tetap menjadi bagian `authentication/api`.
- Folder optional tidak perlu dibuat bila tidak digunakan.

### 23.4 Class/Package Responsibility

| Component | Tanggung jawab |
|---|---|
| `AuthController` | Memetakan HTTP endpoints dan DTO; tidak menjalankan business logic. |
| `LoginUserUseCase` | Validate login intent, lookup user, check active, verify password, issue access/refresh token, record audit per policy. |
| `RefreshAccessTokenUseCase` | Validate refresh token, atomically rotate token, detect reuse, issue access token dan refresh token baru. |
| `LogoutUserUseCase` | Revoke refresh token dan record logout audit. |
| `GetCurrentUserUseCase` | Resolve current authenticated user dan response profile sesuai schema. |
| `UserAccount` | Domain account state, username, role, active status; tidak berisi plaintext password. |
| `UserRepositoryAdapter` | Membaca `users` melalui JPA; tidak memiliki auth workflow. |
| `Argon2PasswordHasher` | Password encode/verify menggunakan Argon2id. |
| `RsaJwtTokenProvider` | Issue/verify RS256 access token sesuai claims/TTL config. |
| Refresh token persistence adapter | Menyimpan hash/digest, expiry, family, rotated/revoked state sesuai ERD extension. |
| `AuthenticationAuditService` | Mencatat login/logout sesuai audit model dan kebijakan yang disepakati. |
| `GlobalExceptionHandler` | Mapping exception ke API error/status sesuai API Schema. |
| `RequestCorrelationConfiguration` | Menjaga `X-Request-Id`, MDC, dan tracing context. |

### 23.5 Coding Style dan Naming Khusus Auth

- Class: `AuthController`, `LoginUserUseCase`, `RefreshAccessTokenUseCase`, `LogoutUserUseCase`, `UserAccount`, `UserJpaEntity`, `UserRepositoryAdapter`.
- DTO: `LoginRequest`, `RefreshTokenRequest`, `LoginResponse`, `RefreshTokenResponse`, `LogoutResponse`, `CurrentUserResponse`.
- Domain enum `UserRole` hanya `OWNER` dan `OPERATOR` sesuai Enum Catalog.
- Gunakan Google Java Format melalui Spotless.
- Constructor injection; no field injection.
- Jangan expose `UserJpaEntity`, `passwordHash`, refresh-token hash, token family ID, signing key, atau raw token ke response.
- Jangan memindahkan rule token lifecycle ke Controller atau Gateway.

### 23.6 DTO, Entity, dan Mapping Rules

**Keputusan global DTO:** semua request/response DTO Auth wajib berupa Java class biasa, bukan Java `record`. Gunakan field private dan akses/constructor yang sesuai kebutuhan serializer/validation; jangan membuat DTO mewarisi JPA entity. DTO tetap menjadi boundary object untuk API Schema.


- `LoginRequest` hanya memiliki `username` dan `password` sesuai API-AUTH-01.
- `RefreshTokenRequest` hanya memiliki `refreshToken` sesuai API-AUTH-02.
- API-AUTH-03 tetap memakai body `refreshToken`; Authorization header clarification masih pending.
- API-AUTH-04 response hanya mengembalikan `id`, `username`, `role`, `isActive` sesuai schema.
- `UserAccount` domain model terpisah dari `UserJpaEntity`.
- `passwordHash` tidak masuk ke response DTO.
- JWT response token hanya dikeluarkan pada API login/refresh sesuai kontrak.
- `expiresInSeconds` merefleksikan access token TTL yang diterbitkan; default 900 detik.
- Jangan menambah field response/request tanpa API Schema reconciliation.

### 23.7 Transaction dan Data Access

- Auth Service memiliki `users` dan `auth_audit_logs`.
- Service lain tidak membaca/mengubah tabel Auth secara langsung.
- User lookup/password verification tidak dilakukan oleh repository.
- Refresh rotation harus atomic pada persistence: consume/revoke old token, detect token family state, and persist new hash in one local transaction.
- Repeated/reused token detection harus menangani concurrent refresh; gunakan locking/conditional update/unique constraint sesuai ERD extension design.
- Logout revokes refresh token server-side. Audit write harus konsisten sesuai model audit; jangan menulis audit yang sama dari Auth dan Core tanpa ownership decision.
- Transaction tidak boleh dibuka selama network call yang tidak diperlukan.
- Physical refresh token table/schema tetap menunggu ERD extension.

### 23.8 Security Implementation

- Password hashing: Argon2id.
- Access JWT: RS256, TTL default 900 detik.
- Refresh token: TTL default 604800 detik, storage hash/digest, rotate on successful refresh, detect reuse, revoke token family.
- Logout revokes refresh token server-side.
- Argon2id cost parameters, JWT claims/issuer/audience, key rotation/provider, raw refresh token format, disabled-user effect, and immediate access token invalidation remain pending as listed in Section 20.
- API response remains unchanged; do not introduce new authentication endpoints without approval.
- Rate limiting must be provided; numeric policy remains pending.

### 23.9 Error Mapping

| Condition | API error code | HTTP |
|---|---|---:|
| Input missing/invalid | `ERR_VALIDATION_FAILED` | 400 |
| Username/password invalid | `ERR_INVALID_CREDENTIALS` | 401 |
| Refresh token invalid/expired/revoked/reuse | `ERR_REFRESH_TOKEN_EXPIRED` (unless API schema is revised) | 401 |
| Logout token invalid/not found | `ERR_UNAUTHORIZED` | 401 |
| Access token expired | `ERR_TOKEN_EXPIRED` | 401 |
| Account inactive | `ERR_ACCOUNT_INACTIVE` | 403 |
| User not found for current token | `ERR_USER_NOT_FOUND` | 404 |

Jangan menambah error code untuk refresh reuse tanpa mengubah API Schema terlebih dahulu; reuse boleh menggunakan contract error yang tersedia dengan detail internal dicatat secara aman.

### 23.10 Logging JSON dan Audit

Auth Service menggunakan Logback + SLF4J dan mengikuti JSON schema pada General & Engineering PRD v1.1 Section 21.10. Konfigurasi berada pada `logback-spring.xml`; gunakan JSON encoder Logback yang disetujui. Field minimal: `timestamp`, `level`, `service=auth-service`, `environment`, `logger`, `message`, `operation`, `outcome`, dan `requestId` bila HTTP. Tambahkan `traceId`, `durationMs`, `errorCode`, `userId` hanya bila tersedia dan aman.

Operation map khusus Auth:

| Operation | Success | Rejection/failure |
|---|---|---|
| `USER_LOGIN` | INFO | WARN untuk invalid/inactive; ERROR hanya untuk internal failure |
| `TOKEN_REFRESH` | INFO | WARN untuk expired/invalid/revoked/reuse; ERROR untuk persistence/signing failure |
| `USER_LOGOUT` | INFO | ERROR untuk internal failure; invalid token mengikuti error policy |
| `CURRENT_USER_LOOKUP` | DEBUG/INFO sesuai log volume | WARN untuk invalid/expired token; ERROR untuk dependency failure |

Tidak pernah log password, password hash, access/refresh token, Authorization header, signing private key, raw RFID UID, atau complete login body. `auth_audit_logs` tetap audit domain dan tidak digantikan oleh application log.

### 23.11 Test Organization

| Test package | Fokus |
|---|---|
| `authentication.api` | Request validation, controller mapping, status/error/envelope. |
| `authentication.application` | Login, refresh rotation, reuse detection, logout use case. |
| `authentication.domain` | Account/role/token-family invariants. |
| `authentication.infrastructure` | Argon2id encoder, RS256 signing/verification, JPA adapters. |
| `user` | User persistence and mapping. |
| `audit` | Audit write and consistency. |
| `support` | Test fixtures, builders, token/key test utilities. |

Test minimum:
- JUnit 5 + Mockito unit tests.
- Spring Boot Test + Testcontainers PostgreSQL integration tests.
- API contract tests against API-AUTH-01..04.
- Argon2id verify, RS256 signature, expiry, invalid signature, wrong key, and secret redaction tests.
- Refresh one-time rotation, duplicate refresh, concurrent refresh, reuse detection, family revocation, expired token, logout revocation.
- Use isolated test keys/credentials/accounts; do not use operational development credentials or prototype transaction data.

### 23.12 Build dan Git Convention untuk Auth

- Gunakan Maven Wrapper; `./mvnw clean verify` menjadi perintah validasi standar.
- Google Java Format via Spotless dan Maven Enforcer menjaga konsistensi kode/dependency.
- Gunakan Conventional Commits dan branch prefixes sesuai General & Engineering PRD v1.1 Section 21.17.
- Pull Request menyertakan hasil test, API/ERD impact, dan manual migration notes bila schema berubah.
- Auth secret/private key tidak boleh masuk repository, test fixture, atau application log.

### 23.13 Service-specific Definition of Done

- [ ] API-AUTH-01..04 sesuai method/path/request/response/error dari API Schema.
- [ ] Argon2id password verify berjalan dan tidak ada plaintext/password hash exposure.
- [ ] RS256 access token diterbitkan dengan default TTL 900 detik.
- [ ] Refresh token default TTL 604800 detik, tersimpan hanya hash/digest, dirotasi setiap refresh sukses, reuse terdeteksi, token family dicabut.
- [ ] Logout mencabut refresh token server-side.
- [ ] Refresh token ERD extension dan migration telah disetujui/dibuat.
- [ ] API response `expiresInSeconds` merefleksikan TTL aktual dan API Schema example 3600 telah direkonsiliasi.
- [ ] Account inactive ditolak; user role berasal dari database.
- [ ] Request ID/trace correlation ada di log tanpa mengubah response JSON envelope.
- [ ] Structured JSON logging, masking, dan audit separation lulus inspeksi.
- [ ] Unit, integration, contract, and security tests lulus.
- [ ] Seluruh PENDING yang memblokir penggunaan operasional telah ditutup.

### 23.14 Service-specific Pending

Mengacu Section 20: Argon2id parameters, JWT issuer/audience/claims/key rotation/provider, refresh token schema/format, immediate access token invalidation, disabled-user behavior, bootstrap/account management, failed-login audit model, manual override audit ownership, API-AUTH-03 Authorization header clarification, rate-limit thresholds, dan numeric NFR target.
